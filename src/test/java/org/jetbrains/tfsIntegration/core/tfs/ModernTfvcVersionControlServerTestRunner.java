package org.jetbrains.tfsIntegration.core.tfs;

import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Change;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ChangeType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ChangeType_type0;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.CheckinWorkItemAction;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Changeset;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.DeletedState;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ExtendedItem;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Item;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemSpec;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.PendingChange;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.RecursionType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.VersionControlLabel;
import com.microsoft.schemas.teamfoundation._2005._06.workitemtracking.clientservices._03.Expression_type0;
import com.microsoft.schemas.teamfoundation._2005._06.workitemtracking.clientservices._03.OperatorType;
import com.microsoft.schemas.teamfoundation._2005._06.workitemtracking.clientservices._03.Query_type0E;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.LocalFilePath;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.history.VcsFileRevision;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.tree.DefaultMutableTreeNode;
import org.jetbrains.tfsIntegration.core.TFSFileRevision;
import org.jetbrains.tfsIntegration.core.TfsBeansHolder;
import org.jetbrains.tfsIntegration.core.tfs.modern.RestDownloadKey;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfvcClientProvider;
import org.jetbrains.tfsIntegration.core.tfs.modern.WitClientProvider;
import org.jetbrains.tfsIntegration.core.tfs.modern.WitRelationQueryHydrator;
import org.jetbrains.tfsIntegration.core.tfs.modern.WitRelationUiMapper;
import org.jetbrains.tfsIntegration.core.tfs.version.ChangesetVersionSpec;
import org.jetbrains.tfsIntegration.core.tfs.version.DateVersionSpec;
import org.jetbrains.tfsIntegration.core.tfs.version.LatestVersionSpec;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItem;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItemField;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItemState;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItemType;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItemsQuery;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.ui.QueriesTreeContext;
import org.jetbrains.tfsIntegration.ui.SavedQueryDefinitionNode;
import org.jetbrains.tfsIntegration.ui.WorkItemRelationRow;
import org.jetbrains.tfsIntegration.ui.WorkItemsQueryResult;
import org.jetbrains.tfsIntegration.tfvc.TfvcAuthMode;
import org.jetbrains.tfsIntegration.tfvc.Page;
import org.jetbrains.tfsIntegration.tfvc.PageRequest;
import org.jetbrains.tfsIntegration.tfvc.TfvcBranch;
import org.jetbrains.tfsIntegration.tfvc.TfvcCapabilities;
import org.jetbrains.tfsIntegration.tfvc.TfvcChange;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangeset;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetCreateRequest;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetQuery;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetRef;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;
import org.jetbrains.tfsIntegration.tfvc.TfvcHttpException;
import org.jetbrains.tfsIntegration.tfvc.TfvcIdentity;
import org.jetbrains.tfsIntegration.tfvc.TfvcItem;
import org.jetbrains.tfsIntegration.tfvc.TfvcLabel;
import org.jetbrains.tfsIntegration.tfvc.TfvcShelveset;
import org.jetbrains.tfsIntegration.tfvc.TfvcUnsupportedOperationException;
import org.jetbrains.tfsIntegration.tfvc.TfvcVersionDescriptor;
import org.jetbrains.tfsIntegration.tfvc.TfvcWorkItem;
import org.jetbrains.tfsIntegration.wit.WitClient;
import org.jetbrains.tfsIntegration.wit.WitException;
import org.jetbrains.tfsIntegration.wit.WitHttpException;
import org.jetbrains.tfsIntegration.wit.WitQueryResult;
import org.jetbrains.tfsIntegration.wit.WitRelationFixtureSupport;
import org.jetbrains.tfsIntegration.wit.WitSavedQuery;
import org.jetbrains.tfsIntegration.wit.WitSavedQueryKind;
import org.jetbrains.tfsIntegration.wit.WitUnsupportedOperationException;
import org.jetbrains.tfsIntegration.wit.WitWorkItem;
import org.jetbrains.tfsIntegration.wit.WitWorkItemRelation;
import org.jetbrains.tfsIntegration.wit.WitWorkItemReference;

public final class ModernTfvcVersionControlServerTestRunner {
  private final List<String> failures = new ArrayList<String>();

  public static void main(String[] args) throws Exception {
    ModernTfvcVersionControlServerTestRunner runner = new ModernTfvcVersionControlServerTestRunner();
    runner.run();
  }

  private void run() throws Exception {
    testProductionConstructorStillCreates();
    testInjectedClientIsUsedByShallowHistory();
    testHistoryPaginationStaysBounded();
    testHistoryDateFiltersUseRestChangesetQuery();
    testHistoryFallsBackToDetailCallsOnlyWhenAnchorItemUnsupported();
    testHistoryDetailFallbackRegistersItemIdsForContentLookup();
    testHistoryAuthFailureDoesNotFallback();
    testInjectedClientIsUsedByQueryChangeset();
    testPathAwareQueryChangesetUsesEmbeddedFallbackForRepositoryDetails();
    testQueryChangesetRegistersItemIdsForDiffContentLookup();
    testInjectedClientIsUsedByDownloadItem();
    testQueryItemUsesRestOnlyForServerPaths();
    testQueryItemDoesNotSendLocalPathToRestClient();
    testQueryItemsRejectsNonAdvancingPagination();
    testQueryItemsRejectsEmptyContinuation();
    testContentRevisionMapsLocalPathBeforeQueryItem();
    testHistoryItemIdBridgeSupportsContentRevisionLookup();
    testAnnotationBuilderLoadsUniqueRevisionContentOnce();
    testAnnotationLikeContentFlowUsesOptimizedHistoryAndRestDownloads();
    testWorkspaceAnnotationHistoryUsesLocalVersionAnchor();
    testWorkspaceAnnotationHistoryAuthFailureDoesNotFallback();
    testAnnotationContentAuthFailureDoesNotFallback();
    testStatusMetadataSmallBatchUsesSingleRestBatch();
    testStatusMetadata201FileBatchUsesTwoRestBatches();
    testStatusMetadataEnrichmentBatchCounts();
    testStatusMetadataRecursiveBatchIsNotRestEnriched();
    testStatusMetadataBatchAuthFailureDoesNotFallback();
    testStatusMetadataEnrichmentFailureKeepsLegacyStatus();
    testStatusMetadataIndexPreservesLocalPendingAndRenameState();
    testInjectedClientIsUsedByQueryLabels();
    testQueryLabelsPaginatesShallowResults();
    testQueryLabelsCanLoadLabelItemsWhenRequested();
    testQueryLabelsAuthFailureDoesNotFallback();
    testInjectedWitClientIsUsedByQueryWorkItems();
    testAllMyUsesMeMacroThroughRuntimeQuery();
    testAllMyActiveUsesMeMacroThroughRuntimeQuery();
    testQueryWorkItemsZeroIdsSkipsBatch();
    testQueryWorkItemsOneAndExactBoundaryBatchCounts();
    testQueryWorkItemsBoundaryBatchCounts();
    testQueryWorkItemsChunksBatchBy200();
    testQueryWorkItemsAuthFailureDoesNotFallback();
    testQueryWorkItemsBatchAuthFailureDoesNotFallback();
    testEntraWitUnsupportedQueryDoesNotFallbackToLegacySoap();
    testEntraAnnotationFallbacksAreBlockedBeforeSoapSourceGuard();
    testEntraWorkspaceAndCheckinNoteFallbacksAreBlockedBeforeSoapSourceGuard();
    testEntraLocalWorkspaceLookupIsGuardedBeforeSoapSourceGuard();
    testQueryWorkItemsNonFlatResultIsUnsupported();
    testQueryWorkItemsTreeResultIsUnsupported();
    testRelationHydratorSkipsBatchForNoRelations();
    testRelationHydratorBatchesUniqueIdsAndPreservesRelations();
    testRelationHydratorBoundaryBatchCounts();
    testRelationHydratorReportsMissingEndpointIds();
    testRelationHydratorAuthFailureDoesNotFallback();
    testRelationUiMapperTreeRowsPreserveRootOrderAndDuplicates();
    testRelationUiMapperOneHopRowsAddSyntheticRootsAndSort();
    testRelationFixtureOneHopAliasAddsSyntheticRootsAndRendersTable();
    testRelationFixtureTreeDuplicatesRenderThroughTable();
    testRelationFixtureCustomRelPreservedWithoutLegacyFields();
    testRelationFixtureMalformedRowsAreUnsupported();
    testWorkItemsQueryResultSupportsModernRelationRows();
    testWorkItemsCheckinParametersPreservesActionsAndRelationRows();
    testWorkItemsTableModelRendersModernRelationRows();
    testSavedListQueryUsesModernWitBridge();
    testSavedLinkTreeQueryTypesRemainLegacyOnly();
    testSavedLinkRuntimeUsesModernRelationBridge();
    testSavedLinkRuntimeUsesFixtureRelationBridge();
    testSavedLinkRuntimeAuthFailureDoesNotFallback();
    testSavedLinkRuntime401DoesNotFallback();
    testQueryWorkItemRelationsByWiqlRejectsUnavailableClient();
    testQueryWorkItemRelationsByWiqlRejectsBlankWiql();
    testQueryWorkItemRelationsByWiqlRejectsMissingHydratedIds();
    testRelationHydratorDoesNotCreateLegacyWorkItemLinkInfo();
    testSourceOwnedLinkRowsConsumeOnlySourceAndTarget();
    testCheckinMutationConsumesActionsNotLinkRows();
    testSavedLinkResultContractPreservesSourceOwnedLinks();
    testWorkItemMutationIsNotOverridden();

    if (!failures.isEmpty()) {
      for (String failure : failures) {
        System.err.println(failure);
      }
      throw new AssertionError(failures.size() + " ModernTfvcVersionControlServer tests failed");
    }
    System.out.println("All Modern TFVC bridge history/annotation tests passed");
  }

  private void testProductionConstructorStillCreates() {
    ModernTfvcVersionControlServer server =
        new ModernTfvcVersionControlServer(URI.create("https://dev.azure.com/example"), beans(), "prod");
    assertTrue(server != null, "production constructor should create server");
  }

  private void testInjectedClientIsUsedByShallowHistory() throws Exception {
    String path = "$/Project Folder/File #1 + Percent%File.cs";
    String fullComment = "Full changeset comment preserved for Repository and Show History without per-row detail hydration.";
    CountingTfvcClient client = new CountingTfvcClient();
    client.itemsByPath.put(path, item(42, 307899, path, false));
    client.changesetRefs.add(ref(307899, fullComment));
    client.changesetRefs.add(ref(307898));
    client.changesetRefs.add(ref(307897));

    List history = server(client).queryHistory("ws", "owner", itemSpec(path, null), null,
        LatestVersionSpec.INSTANCE, new ChangesetVersionSpec(1), LatestVersionSpec.INSTANCE,
        10, null, "history");

    assertEquals(3, history.size(), "history size");
    assertEquals(1, client.getItemCalls, "history anchor item calls");
    assertEquals(1, client.listChangesetsCalls, "history list calls");
    assertEquals(0, client.getChangesetChangesCalls, "history should not fetch per-changeset details");
    Changeset first = (Changeset) history.get(0);
    assertEquals(fullComment, first.getComment(), "history should preserve the full changeset comment from REST list rows");
    Change firstChange = first.getChanges().getChange()[0];
    assertEquals(42, firstChange.getItem().getItemid(), "history item id");
    assertEquals(307899, firstChange.getItem().getCs(), "history shallow item changeset");
    assertEquals(path, firstChange.getItem().getItem(), "history path");
  }

  private void testHistoryPaginationStaysBounded() throws Exception {
    String path = "$/Project/File.cs";
    CountingTfvcClient client = new CountingTfvcClient();
    client.itemsByPath.put(path, item(77, 400, path, false));
    for (int i = 0; i < 300; i++) {
      client.changesetRefs.add(ref(400 - i));
    }

    List history = server(client).queryHistory("ws", "owner", itemSpec(path, null), null,
        LatestVersionSpec.INSTANCE, new ChangesetVersionSpec(1), LatestVersionSpec.INSTANCE,
        300, null, "history");

    assertEquals(300, history.size(), "paged history size");
    assertEquals(1, client.getItemCalls, "paged history anchor item calls");
    assertEquals(2, client.listChangesetsCalls, "paged history list calls");
    assertEquals(0, client.getChangesetChangesCalls, "paged history detail calls");
    assertEquals(Integer.valueOf(256), client.listChangesetsTops.get(0), "first page top");
    assertEquals(Integer.valueOf(44), client.listChangesetsTops.get(1), "second page top");
    assertEquals(Integer.valueOf(256), client.listChangesetsSkips.get(1), "second page skip");
  }

  private void testHistoryDateFiltersUseRestChangesetQuery() throws Exception {
    String path = "$/Project/File.cs";
    CountingTfvcClient client = new CountingTfvcClient();
    client.itemsByPath.put(path, item(77, 500, path, false));
    client.changesetRefs.add(ref(500));
    Instant from = Instant.parse("2026-04-07T00:00:00Z");
    Instant to = Instant.parse("2026-04-08T00:00:00Z");

    List history = server(client).queryHistory("ws", "owner", itemSpec(path, null), null,
        LatestVersionSpec.INSTANCE, new DateVersionSpec(Date.from(from)), new DateVersionSpec(Date.from(to)),
        10, null, "history");

    assertEquals(1, history.size(), "date-filtered history size");
    assertEquals(1, client.getItemCalls, "date-filtered history anchor item calls");
    assertEquals(1, client.listChangesetsCalls, "date-filtered history list calls");
    assertEquals(from, queryField(client.listChangesetQueries.get(0), "fromDate"), "REST history fromDate");
    assertEquals(to, queryField(client.listChangesetQueries.get(0), "toDate"), "REST history toDate");
  }

  private void testHistoryFallsBackToDetailCallsOnlyWhenAnchorItemUnsupported() throws Exception {
    String path = "$/Project/File.cs";
    CountingTfvcClient client = new CountingTfvcClient();
    client.getItemException = new TfvcUnsupportedOperationException("item endpoint unsupported");
    client.changesetRefs.add(ref(103));
    client.changesetRefs.add(ref(102));
    client.changesetRefs.add(ref(101));
    client.changesByChangeset.put(103, Collections.singletonList(new TfvcChange(item(10, 103, path, false), "edit", null)));
    client.changesByChangeset.put(102, Collections.singletonList(new TfvcChange(item(10, 102, path, false), "edit", null)));
    client.changesByChangeset.put(101, Collections.singletonList(new TfvcChange(item(10, 101, path, false), "edit", null)));

    List history = server(client).queryHistory("ws", "owner", itemSpec(path, null), null,
        LatestVersionSpec.INSTANCE, new ChangesetVersionSpec(1), LatestVersionSpec.INSTANCE,
        10, null, "history");

    assertEquals(3, history.size(), "fallback history size");
    assertEquals(1, client.getItemCalls, "fallback anchor attempted once");
    assertEquals(3, client.getChangesetChangesCalls, "unsupported anchor falls back to previous exact-detail behavior");
  }

  private void testHistoryDetailFallbackRegistersItemIdsForContentLookup() throws Exception {
    String path = "$/Project/File.cs";
    CountingTfvcClient client = new CountingTfvcClient();
    client.getItemException = new TfvcUnsupportedOperationException("item endpoint unsupported for history anchor");
    client.changesetRefs.add(ref(103));
    client.changesByChangeset.put(103,
        Collections.singletonList(new TfvcChange(item(10, 103, path, false), "edit", null)));

    ModernTfvcVersionControlServer server = server(client);
    List history = server.queryHistory("ws", "owner", itemSpec(path, null), null,
        LatestVersionSpec.INSTANCE, new ChangesetVersionSpec(1), LatestVersionSpec.INSTANCE,
        10, null, "history");

    client.getItemException = null;
    client.itemsByPath.put(path + "@103", item(10, 103, path, false));
    int itemId = ((Changeset) history.get(0)).getChanges().getChange()[0].getItem().getItemid();
    Item item = server.queryItemById(itemId, 103, true, null, "annotation item");

    assertEquals(path, item.getItem(), "history detail fallback should register item path for item-id lookup");
    assertTrue(RestDownloadKey.isRestDownloadKey(item.getDurl()),
        "history detail fallback item-id lookup should create a REST download key");
    assertEquals(path + "@103", client.getItemKeys.get(client.getItemKeys.size() - 1),
        "history detail fallback should query content metadata by the registered server path");
  }

  private void testHistoryAuthFailureDoesNotFallback() throws Exception {
    String path = "$/Project/File.cs";
    CountingTfvcClient client = new CountingTfvcClient();
    client.getItemException = new TfvcHttpException(401, URI.create("https://example.invalid/_apis/tfvc/items"),
        "{\"message\":\"denied token=secret\"}");
    try {
      server(client).queryHistory("ws", "owner", itemSpec(path, null), null,
          LatestVersionSpec.INSTANCE, new ChangesetVersionSpec(1), LatestVersionSpec.INSTANCE,
          10, null, "history");
      fail("401 history anchor failure should not fallback");
    } catch (TfsException expected) {
      assertTrue(expected.getMessage().contains("status=401"), "401 should be surfaced");
    }
    assertEquals(1, client.getItemCalls, "auth failure item calls");
    assertEquals(0, client.listChangesetsCalls, "auth failure should stop before history list");
    assertEquals(0, client.getChangesetChangesCalls, "auth failure should not use legacy-style detail fallback");
  }

  private void testInjectedClientIsUsedByQueryChangeset() throws Exception {
    String path = "$/Project/File.cs";
    CountingTfvcClient client = new CountingTfvcClient();
    client.changesetMetadata.put(200, ref(200));
    List<TfvcChange> changes = new ArrayList<TfvcChange>();
    for (int i = 0; i < 260; i++) {
      changes.add(new TfvcChange(item(20, 200, path + i, false), "edit", null));
    }
    client.changesByChangeset.put(200, changes);

    Changeset changeset = server(client).queryChangeset(200, null, "changeset");

    assertEquals(1, client.getChangesetCalls, "queryChangeset metadata calls");
    assertEquals(2, client.getChangesetChangesCalls, "queryChangeset paged change calls");
    assertEquals(260, changeset.getChanges().getChange().length, "queryChangeset change count");
  }

  private void testPathAwareQueryChangesetUsesEmbeddedFallbackForRepositoryDetails() throws Exception {
    String path = "$/Project/File.cs";
    CountingTfvcClient client = new CountingTfvcClient();
    client.getChangesetChangesException =
        new TfvcUnsupportedOperationException("TFVC changeset changes REST endpoint is not supported by this server.");
    client.changesetMetadata.put(201, ref(201));
    client.changesByChangeset.put(201,
        Collections.singletonList(new TfvcChange(item(21, 201, path, false), "edit", null)));

    Changeset changeset = server(client).queryChangeset(201, path, null, "changeset");

    assertEquals(path, client.clientForPaths.get(0), "path-aware queryChangeset should select REST client by server path");
    assertEquals(2, client.getChangesetCalls, "path-aware queryChangeset should retry metadata with embedded changes");
    assertEquals(1, client.getChangesetChangesCalls, "path-aware queryChangeset should try changed-items endpoint first");
    assertEquals(1, changeset.getChanges().getChange().length, "embedded fallback change count");
    assertEquals(path, changeset.getChanges().getChange()[0].getItem().getItem(), "embedded fallback path");
  }

  private void testQueryChangesetRegistersItemIdsForDiffContentLookup() throws Exception {
    String path = "$/Project/File.cs";
    CountingTfvcClient client = new CountingTfvcClient();
    client.changesetMetadata.put(200, ref(200));
    client.changesByChangeset.put(200,
        Collections.singletonList(new TfvcChange(item(20, 200, path, false), "edit", null)));
    client.itemsByPath.put(path + "@199", item(20, 199, path, false));

    ModernTfvcVersionControlServer server = server(client);
    server.queryChangeset(200, null, "changeset");
    Item previous = server.queryItemById(20, 199, true, null, "previous item");

    assertEquals(path, previous.getItem(), "queryChangeset should register item path for later item-id lookup");
    assertTrue(RestDownloadKey.isRestDownloadKey(previous.getDurl()),
        "item-id lookup after queryChangeset should create REST download key");
    assertEquals(path + "@199", client.getItemKeys.get(client.getItemKeys.size() - 1),
        "item-id lookup after queryChangeset should query the requested previous changeset");
  }

  private void testInjectedClientIsUsedByDownloadItem() throws Exception {
    String path = "$/Проект/Folder With Space/File #1 + %.cs";
    CountingTfvcClient client = new CountingTfvcClient();
    client.contentByPath.put(path + "@307899", "content".getBytes(StandardCharsets.UTF_8));
    ByteArrayOutputStream out = new ByteArrayOutputStream();

    server(client).downloadItem(null, RestDownloadKey.create(path, 307899), out, "download");

    assertEquals(1, client.getItemContentCalls, "download content calls");
    assertEquals("content", new String(out.toByteArray(), StandardCharsets.UTF_8), "download content");
    assertEquals(path, client.getItemContentPaths.get(0), "download path");
  }

  private void testQueryItemUsesRestOnlyForServerPaths() throws Exception {
    String path = "$/Project/File.cs";
    CountingTfvcClient client = new CountingTfvcClient();
    client.itemsByPath.put(path + "@7", item(88, 7, path, false));

    Item item = server(client).queryItem("ws", "owner", path,
        new ChangesetVersionSpec(7), DeletedState.Any, true, null, "query item");

    assertEquals(1, client.clientForPaths.size(), "server path should select REST client");
    assertEquals(path, client.clientForPaths.get(0), "server path passed to REST client factory");
    assertEquals(1, client.getItemCalls, "server path should query REST item");
    assertEquals(path, client.getItemPaths.get(0), "REST item query should use TFVC server path");
    assertEquals(88, item.getItemid(), "REST query item id");
    assertTrue(RestDownloadKey.isRestDownloadKey(item.getDurl()), "REST query item should create REST download key");
  }

  private void testQueryItemDoesNotSendLocalPathToRestClient() {
    FilePath localFile = localPath("C:/workspace/Project/File.cs");
    String localTfvcPath = VersionControlPath.toTfsRepresentation(localFile);
    CountingTfvcClient client = new CountingTfvcClient();

    try {
      server(client).queryItem("ws", "owner", localTfvcPath,
          new ChangesetVersionSpec(7), DeletedState.Any, true, null, "query item");
    } catch (Throwable ignored) {
      // The legacy fallback may be unavailable in the standalone test environment. The guard under test is that
      // REST never receives a local filesystem path.
    }

    assertEquals(0, client.clientForPaths.size(), "local path must not select REST client");
    assertEquals(0, client.getItemCalls, "local path must not be sent to REST getItem");
    assertEquals(0, client.getItemContentCalls, "local path must not be sent to REST getItemContent");
  }

  private void testQueryItemsRejectsNonAdvancingPagination() {
    String root = "$/Project";
    TfvcItem child = item(11, 22, "$/Project/File.cs", false);
    CountingTfvcClient client = new CountingTfvcClient();
    client.listItemsPages.add(new Page<TfvcItem>(
        Collections.singletonList(child), PageRequest.first(256), true));
    client.listItemsPages.add(new Page<TfvcItem>(
        Collections.singletonList(child), PageRequest.first(256).next(), true));

    try {
      server(client).queryItems(itemSpec(root, RecursionType.Full), LatestVersionSpec.INSTANCE, null, "query items");
      fail("queryItems should reject repeated REST listItems pages");
    } catch (TfsException e) {
      assertTrue(e.getMessage().contains("pagination did not advance"),
          "queryItems should expose non-advancing pagination failures");
    }
    assertEquals(2, client.listItemsCalls, "queryItems should stop after repeated page is detected");
  }

  private void testQueryItemsRejectsEmptyContinuation() {
    String root = "$/Project";
    CountingTfvcClient client = new CountingTfvcClient();
    client.listItemsPages.add(new Page<TfvcItem>(
        Collections.<TfvcItem>emptyList(), PageRequest.first(256), true));

    try {
      server(client).queryItems(itemSpec(root, RecursionType.Full), LatestVersionSpec.INSTANCE, null, "query items");
      fail("queryItems should reject empty continuation pages");
    } catch (TfsException e) {
      assertTrue(e.getMessage().contains("empty continuation"),
          "queryItems should expose empty continuation pagination failures");
    }
    assertEquals(1, client.listItemsCalls, "queryItems should stop on an empty continuation page");
  }

  private void testContentRevisionMapsLocalPathBeforeQueryItem() throws Exception {
    String source = new String(Files.readAllBytes(Paths.get(
        "src/main/java/org/jetbrains/tfsIntegration/core/revision/TFSContentRevision.java")), StandardCharsets.UTF_8);

    assertTrue(source.contains("workspace.findServerPathsByLocalPath(localPath, false, project)"),
        "content revision should map local paths through workspace mappings before queryItem");
    assertTrue(!source.contains("VersionControlPath.toTfsRepresentation(localPath)"),
        "content revision must not pass local TFS representation paths into queryItem");
  }

  private void testHistoryItemIdBridgeSupportsContentRevisionLookup() throws Exception {
    String path = "$/Project/File.cs";
    CountingTfvcClient client = new CountingTfvcClient();
    client.itemsByPath.put(path, item(88, 307899, path, false));
    client.changesetRefs.add(ref(307899));

    ModernTfvcVersionControlServer server = server(client);
    List history = server.queryHistory("ws", "owner", itemSpec(path, null), null,
        LatestVersionSpec.INSTANCE, new ChangesetVersionSpec(1), LatestVersionSpec.INSTANCE,
        1, null, "history");
    int itemId = ((Changeset) history.get(0)).getChanges().getChange()[0].getItem().getItemid();
    Item item = server.queryItemById(itemId, 307899, true, null, "item by id");

    assertEquals(88, item.getItemid(), "item-id bridge item id");
    assertEquals(path, item.getItem(), "item-id bridge path");
    assertTrue(RestDownloadKey.isRestDownloadKey(item.getDurl()), "item-id bridge should create REST download key");
    assertEquals(2, client.getItemCalls, "history anchor plus item-id bridge calls");
  }

  private void testAnnotationBuilderLoadsUniqueRevisionContentOnce() throws Exception {
    List<TFSFileRevision> revisions = new ArrayList<TFSFileRevision>();
    revisions.add(fileRevision(3));
    revisions.add(fileRevision(2));
    revisions.add(fileRevision(1));

    final Map<Integer, String> contents = new LinkedHashMap<Integer, String>();
    contents.put(Integer.valueOf(3), "alpha\nbeta changed\ngamma\n");
    contents.put(Integer.valueOf(2), "alpha\nbeta\ngamma\n");
    contents.put(Integer.valueOf(1), "alpha\ngamma\n");
    final Map<Integer, Integer> contentCalls = new LinkedHashMap<Integer, Integer>();

    AnnotationBuilder builder = new AnnotationBuilder(revisions, new AnnotationBuilder.ContentProvider() {
      @Override
      public String getContent(TFSFileRevision revision) throws VcsException {
        Integer changeset = Integer.valueOf(revision.getRevisionNumber().getValue());
        Integer current = contentCalls.get(changeset);
        contentCalls.put(changeset, Integer.valueOf(current == null ? 1 : current.intValue() + 1));
        return contents.get(changeset);
      }
    });

    assertEquals(4, builder.getLineRevisions().length, "annotation line count");
    assertEquals(Integer.valueOf(1), contentCalls.get(Integer.valueOf(3)), "annotation current revision content calls");
    assertEquals(Integer.valueOf(1), contentCalls.get(Integer.valueOf(2)), "annotation previous revision content calls");
    assertEquals(Integer.valueOf(1), contentCalls.get(Integer.valueOf(1)), "annotation oldest revision content calls");
  }

  private void testAnnotationLikeContentFlowUsesOptimizedHistoryAndRestDownloads() throws Exception {
    String path = "$/Проект/Folder With Space/File #1 + Percent%File.cs";
    CountingTfvcClient client = new CountingTfvcClient();
    client.itemsByPath.put(path, item(91, 3, path, false));
    client.itemsByPath.put(path + "@3", item(91, 3, path, false));
    client.itemsByPath.put(path + "@2", item(91, 2, path, false));
    client.itemsByPath.put(path + "@1", item(91, 1, path, false));
    client.changesetRefs.add(ref(3));
    client.changesetRefs.add(ref(2));
    client.changesetRefs.add(ref(1));
    client.contentByPath.put(path + "@3", "new\nline\n".getBytes(StandardCharsets.UTF_8));
    client.contentByPath.put(path + "@2", "old\nline\n".getBytes(StandardCharsets.UTF_8));
    client.contentByPath.put(path + "@1", "base\nline\n".getBytes(StandardCharsets.UTF_8));

    ModernTfvcVersionControlServer server = server(client);
    List history = server.queryHistory("ws", "owner", itemSpec(path, null), null,
        LatestVersionSpec.INSTANCE, new ChangesetVersionSpec(1), LatestVersionSpec.INSTANCE,
        3, null, "history");
    for (Object row : history) {
      Changeset changeset = (Changeset) row;
      int itemId = changeset.getChanges().getChange()[0].getItem().getItemid();
      Item item = server.queryItemById(itemId, changeset.getCset(), true, null, "annotation item");
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      server.downloadItem(null, item.getDurl(), out, "annotation content");
      assertTrue(out.size() > 0, "annotation content should load for " + changeset.getCset());
    }

    assertEquals(3, history.size(), "annotation-like history size");
    assertEquals(1, client.listChangesetsCalls, "annotation-like history list calls");
    assertEquals(0, client.getChangesetChangesCalls, "annotation-like path should not fetch changes per history row");
    assertEquals(4, client.getItemCalls, "annotation-like anchor plus per-revision item lookup");
    assertEquals(path + "@Latest", client.getItemKeys.get(0), "annotation-like history anchor item version");
    assertEquals(path + "@3", client.getItemKeys.get(1), "annotation-like latest item metadata version");
    assertEquals(path + "@2", client.getItemKeys.get(2), "annotation-like previous item metadata version");
    assertEquals(path + "@1", client.getItemKeys.get(3), "annotation-like oldest item metadata version");
    assertEquals(Boolean.FALSE, client.getItemIncludeContent.get(1), "annotation item metadata lookup should not inline content");
    assertEquals(Boolean.FALSE, client.getItemIncludeContent.get(2), "annotation previous metadata lookup should not inline content");
    assertEquals(Boolean.FALSE, client.getItemIncludeContent.get(3), "annotation oldest metadata lookup should not inline content");
    assertEquals(3, client.getItemContentCalls, "annotation-like content calls");
    assertEquals(path + "@3", client.getItemContentKeys.get(0), "annotation-like latest content key");
    assertEquals(path + "@2", client.getItemContentKeys.get(1), "annotation-like previous content key");
    assertEquals(path + "@1", client.getItemContentKeys.get(2), "annotation-like oldest content key");
  }

  private void testWorkspaceAnnotationHistoryUsesLocalVersionAnchor() throws Exception {
    String path = "$/Project Folder/File #1.cs";
    CountingTfvcClient client = new CountingTfvcClient();
    client.itemsByPath.put(path + "@42", item(91, 42, path, false));
    client.changesetRefs.add(ref(42));
    client.changesetRefs.add(ref(41));

    List history = server(client).queryHistory(workspace(), path, false, null,
        new ChangesetVersionSpec(1), new ChangesetVersionSpec(42), null, "annotation", 10);

    assertEquals(2, history.size(), "workspace annotation history size");
    assertEquals(1, client.getItemCalls, "workspace annotation anchor calls");
    assertEquals(path + "@42", client.getItemKeys.get(0), "workspace annotation must anchor at lver, not latest");
    assertEquals(1, client.listChangesetsCalls, "workspace annotation list calls");
    assertEquals(0, client.getChangesetChangesCalls, "workspace annotation should keep shallow history");
  }

  private void testWorkspaceAnnotationHistoryAuthFailureDoesNotFallback() throws Exception {
    String path = "$/Project/File.cs";
    CountingTfvcClient client = new CountingTfvcClient();
    client.getItemException = new TfvcHttpException(403, URI.create("https://example.invalid/_apis/tfvc/items"),
        "{\"message\":\"denied token=secret\"}");
    try {
      server(client).queryHistory(workspace(), path, false, null,
          new ChangesetVersionSpec(1), new ChangesetVersionSpec(42), null, "annotation", 10);
      fail("403 workspace annotation history anchor should not fallback");
    } catch (TfsException expected) {
      assertTrue(expected.getMessage().contains("status=403"), "403 should be surfaced");
    }
    assertEquals(1, client.getItemCalls, "workspace annotation auth failure item calls");
    assertEquals(0, client.listChangesetsCalls, "workspace annotation auth failure should stop before list");
    assertEquals(0, client.getChangesetChangesCalls, "workspace annotation auth failure should not detail fallback");
  }

  private void testAnnotationContentAuthFailureDoesNotFallback() throws Exception {
    String path = "$/Project/File.cs";
    CountingTfvcClient client = new CountingTfvcClient();
    client.itemsByPath.put(path, item(55, 9, path, false));
    ModernTfvcVersionControlServer server = server(client);
    Item learned = server.queryItem("ws", "owner", path, LatestVersionSpec.INSTANCE, DeletedState.Any,
        false, null, "learn item");
    assertEquals(55, learned.getItemid(), "learned item id");

    client.getItemException = new TfvcHttpException(403, URI.create("https://example.invalid/_apis/tfvc/items"),
        "{\"message\":\"denied token=secret\"}");
    try {
      server.queryItemById(55, 9, true, null, "annotation item");
      fail("403 item-id content lookup should not fallback to legacy success");
    } catch (TfsException expected) {
      assertTrue(expected.getMessage().contains("status=403"), "403 should be surfaced");
    }
  }

  private void testStatusMetadataEnrichmentBatchCounts() throws Exception {
    CountingTfvcClient client = new CountingTfvcClient();
    List<String> paths = new ArrayList<String>();
    for (int i = 1; i <= 250; i++) {
      String path = "$/Project/File" + i + ".cs";
      paths.add(path);
      client.batchItemsByPath.put(path, item(i, 100 + i, path, false));
    }
    paths.add("$/Project/File1.cs");

    Method loadItemsBatch = ModernTfvcVersionControlServer.class.getDeclaredMethod("loadItemsBatch",
        TfvcClient.class, List.class);
    loadItemsBatch.setAccessible(true);
    Map result = (Map) loadItemsBatch.invoke(server(client), client, paths);

    assertEquals(250, result.size(), "status metadata batch should dedupe duplicate paths");
    assertEquals(2, client.getItemsBatchCalls, "status metadata should batch by 200");
    assertEquals(Integer.valueOf(200), client.getItemsBatchSizes.get(0), "status metadata first batch size");
    assertEquals(Integer.valueOf(50), client.getItemsBatchSizes.get(1), "status metadata second batch size");
    assertEquals("$/Project/File1.cs", client.getItemsBatchPathBatches.get(0).get(0),
        "status metadata first path preserved");
  }

  private void testStatusMetadataSmallBatchUsesSingleRestBatch() throws Exception {
    CountingTfvcClient client = new CountingTfvcClient();
    List<String> paths = new ArrayList<String>();
    for (int i = 1; i <= 3; i++) {
      String path = "$/Project/Small" + i + ".cs";
      paths.add(path);
      client.batchItemsByPath.put(path, item(i, 200 + i, path, false));
    }

    Map result = invokeLoadItemsBatch(client, paths);

    assertEquals(3, result.size(), "small status metadata batch result size");
    assertEquals(1, client.getItemsBatchCalls, "small status metadata should use one REST itembatch call");
    assertEquals(Integer.valueOf(3), client.getItemsBatchSizes.get(0), "small status metadata batch size");
    assertEquals(0, client.getItemCalls, "small status metadata should not use per-file getItem");
    assertEquals(0, client.listItemsCalls, "small status metadata should not run REST tree list");
  }

  private void testStatusMetadata201FileBatchUsesTwoRestBatches() throws Exception {
    CountingTfvcClient client = new CountingTfvcClient();
    List<String> paths = new ArrayList<String>();
    for (int i = 1; i <= 201; i++) {
      String path = "$/Project/Batch" + i + ".cs";
      paths.add(path);
      client.batchItemsByPath.put(path, item(i, 300 + i, path, false));
    }

    Map result = invokeLoadItemsBatch(client, paths);

    assertEquals(201, result.size(), "201-file status metadata result size");
    assertEquals(2, client.getItemsBatchCalls, "201-file status metadata should chunk into 200 + 1");
    assertEquals(Integer.valueOf(200), client.getItemsBatchSizes.get(0), "201-file first batch size");
    assertEquals(Integer.valueOf(1), client.getItemsBatchSizes.get(1), "201-file second batch size");
    assertEquals(0, client.getItemCalls, "201-file status metadata should not use per-file getItem");
    assertEquals(0, client.listItemsCalls, "201-file status metadata should not run REST tree list");
  }

  private void testStatusMetadataRecursiveBatchIsNotRestEnriched() throws Exception {
    List itemSpecs = new ArrayList();
    itemSpecs.add(itemSpec("$/Project/File.cs", RecursionType.None));
    itemSpecs.add(itemSpec("$/Project/Recursive", RecursionType.Full));
    List extendedItems = new ArrayList();
    extendedItems.add(extendedItemForStatus(1, localPath("/workspace/File.cs"), "$/Project/File.cs"));

    Method canSafelyEnrichStatusItems = ModernTfvcVersionControlServer.class.getDeclaredMethod(
        "canSafelyEnrichStatusItems", List.class, List.class);
    canSafelyEnrichStatusItems.setAccessible(true);
    Boolean result = (Boolean) canSafelyEnrichStatusItems.invoke(server(new CountingTfvcClient()), itemSpecs,
        extendedItems);

    assertEquals(Boolean.FALSE, result, "recursive status batches should remain legacy-only for metadata enrichment");
  }

  private void testStatusMetadataBatchAuthFailureDoesNotFallback() throws Exception {
    CountingTfvcClient client = new CountingTfvcClient();
    client.getItemsBatchException = new TfvcHttpException(403,
        URI.create("https://example.invalid/_apis/tfvc/itembatch"), "{\"message\":\"denied\"}");
    List<String> paths = new ArrayList<String>();
    paths.add("$/Project/File.cs");

    try {
      invokeLoadItemsBatch(client, paths);
      fail("status metadata 403 should not fallback to per-file or tree REST calls");
    } catch (InvocationTargetException expected) {
      assertTrue(expected.getCause() instanceof TfvcHttpException,
          "status metadata 403 should propagate as an auth failure");
    }
    assertEquals(1, client.getItemsBatchCalls, "status metadata auth failure should occur on selected batch call");
    assertEquals(0, client.getItemCalls, "status metadata auth failure should not fallback to per-file getItem");
    assertEquals(0, client.listItemsCalls, "status metadata auth failure should not fallback to REST tree list");
  }

  private void testStatusMetadataEnrichmentFailureKeepsLegacyStatus() throws Exception {
    CountingTfvcClient client = new CountingTfvcClient();
    client.getItemsBatchRuntimeException = new IllegalArgumentException("unexpected REST itembatch shape");
    ExtendedItem legacyItem = extendedItemForStatus(15, localPath("/workspace/File.cs"), "$/Project/File.cs");
    PendingChange pendingChange = pendingChangeForStatus(15, localPath("/workspace/File.cs"), "$/Project/File.cs");
    VersionControlServer.ExtendedItemsAndPendingChanges legacy =
        new VersionControlServer.ExtendedItemsAndPendingChanges(
            Collections.singletonList(pendingChange),
            Collections.singletonList(legacyItem));
    List itemSpecs = Collections.singletonList(itemSpec("$/Project/File.cs", RecursionType.None));

    VersionControlServer.ExtendedItemsAndPendingChanges result =
        invokeTryEnrichStatusMetadata(client, legacy, itemSpecs);

    assertTrue(result == legacy, "REST enrichment failure should keep original legacy status result");
    assertEquals(1, client.getItemsBatchCalls, "REST enrichment failure should happen on selected batch call");
    assertEquals(0, client.getItemCalls, "REST enrichment failure should not fallback to per-file getItem");
    assertEquals(0, client.listItemsCalls, "REST enrichment failure should not fallback to REST tree list");
    assertEquals(9, legacyItem.getLatest(), "legacy latest version should remain unchanged after failed enrichment");
  }

  private void testStatusMetadataIndexPreservesLocalPendingAndRenameState() {
    FilePath cleanPath = localPath("/workspace/Clean.cs");
    FilePath renamedPath = localPath("/workspace/New.cs");
    ExtendedItem cleanItem = extendedItemForStatus(11, cleanPath, "$/Project/Clean.cs");
    ExtendedItem renameItem = extendedItemForStatus(12, renamedPath, "$/Project/New.cs");
    renameItem.setSitem("$/Project/Old.cs");
    renameItem.setTitem("$/Project/New.cs");
    PendingChange pendingRename = pendingChangeForStatus(12, renamedPath, "$/Project/New.cs");
    pendingRename.setSrcitem("$/Project/Old.cs");

    Map pendingChanges = new LinkedHashMap();
    pendingChanges.put(pendingRename.getItemid(), pendingRename);
    Map extendedItems = new LinkedHashMap();
    extendedItems.put(cleanItem.getItemid(), cleanItem);
    extendedItems.put(renameItem.getItemid(), renameItem);

    StatusMetadataIndex index = new StatusMetadataIndex(pendingChanges, extendedItems);

    assertEquals(null, index.findPendingChange(cleanPath), "clean file should not have pending state");
    assertTrue(index.removeExtendedItem(cleanPath) == cleanItem, "clean file extended item lookup");
    assertTrue(index.findPendingChange(renamedPath) == pendingRename, "rename pending state should be matched by local path");
    ExtendedItem matchedRename = index.removeExtendedItemFor(pendingRename);
    assertTrue(matchedRename == renameItem, "rename extended item should be removed by pending item id");
    assertEquals("$/Project/Old.cs", matchedRename.getSitem(), "rename source path should be preserved");
    assertEquals("$/Project/New.cs", matchedRename.getTitem(), "rename target path should be preserved");
    assertEquals(0, index.remainingExtendedItems().size(), "matched local items should not be revisited as recursive leftovers");
  }

  private void testInjectedClientIsUsedByQueryLabels() throws Exception {
    CountingTfvcClient client = new CountingTfvcClient();
    client.labels.add(label("2882", "Release #1 + %", "$/Project Folder", "DOMAIN\\owner"));
    client.labels.add(label("2883", "Unicode", "$/Проект", "DOMAIN\\owner"));

    List<VersionControlLabel> labels = server(client).queryLabels("Release #1 + %", "$/Project Folder",
        "DOMAIN\\owner", false, null, null, false, null, "labels");

    assertEquals(2, labels.size(), "queryLabels result count");
    assertEquals(1, client.listLabelsCalls, "queryLabels list calls");
    assertEquals(0, client.getLabelItemsCalls, "queryLabels should not load items by default");
    assertEquals("$/Project Folder", client.listLabelScopes.get(0), "queryLabels scope");
    assertEquals("Release #1 + %", client.listLabelNames.get(0), "queryLabels name");
    assertEquals("DOMAIN\\owner", client.listLabelOwners.get(0), "queryLabels owner");
    assertEquals("Release #1 + %", labels.get(0).getName(), "legacy label name");
    assertEquals("$/Project Folder", labels.get(0).getScope(), "legacy label scope");
    assertEquals("DOMAIN\\owner", labels.get(0).getOwner(), "legacy label owner");
    assertEquals("$/Project Folder", client.clientForPaths.get(0), "queryLabels should select REST client by scope");
  }

  private void testQueryLabelsCanLoadLabelItemsWhenRequested() throws Exception {
    String path = "$/Project Folder/File #1.cs";
    CountingTfvcClient client = new CountingTfvcClient();
    client.labels.add(label("2882", "Release", "$/Project Folder", "DOMAIN\\owner"));
    client.labelItemsById.put("2882", Collections.singletonList(item(7, 12, path, false)));

    List<VersionControlLabel> labels = server(client).queryLabels("Release", "$/Project Folder",
        "DOMAIN\\owner", true, null, null, true, null, "labels");

    assertEquals(1, labels.size(), "label item labels count");
    assertEquals(1, client.listLabelsCalls, "label item list calls");
    assertEquals(1, client.getLabelItemsCalls, "label items calls");
    assertEquals("2882", client.getLabelItemIds.get(0), "label item id");
    assertEquals(path, labels.get(0).getItems().getItem()[0].getItem(), "mapped label item path");
    assertTrue(RestDownloadKey.isRestDownloadKey(labels.get(0).getItems().getItem()[0].getDurl()),
        "mapped label item download marker");
  }

  private void testQueryLabelsPaginatesShallowResults() throws Exception {
    CountingTfvcClient client = new CountingTfvcClient();
    for (int i = 0; i < 120; i++) {
      client.labels.add(label(Integer.toString(3000 + i), "Release " + i, "$/Project", "owner"));
    }

    List<VersionControlLabel> labels = server(client).queryLabels(null, "$/Project", null,
        false, null, null, false, null, "labels");

    assertEquals(120, labels.size(), "paged labels count");
    assertEquals(2, client.listLabelsCalls, "paged labels list calls");
    assertEquals(Integer.valueOf(100), client.listLabelsTops.get(0), "first labels page top");
    assertEquals(Integer.valueOf(100), client.listLabelsSkips.get(1), "second labels page skip");
    assertEquals(0, client.getLabelItemsCalls, "paged shallow labels should not load items");
  }

  private void testQueryLabelsAuthFailureDoesNotFallback() throws Exception {
    CountingTfvcClient client = new CountingTfvcClient();
    client.listLabelsException = new TfvcHttpException(401, URI.create("https://example.invalid/_apis/tfvc/labels"),
        "{\"message\":\"denied token=secret\"}");
    try {
      server(client).queryLabels("Release", "$/Project", "owner", false, null, null, false, null, "labels");
      fail("401 label query failure should not fallback to legacy success");
    } catch (TfsException expected) {
      assertTrue(expected.getMessage().contains("status=401"), "401 label query should be surfaced");
    }
    assertEquals(1, client.listLabelsCalls, "label auth failure list calls");
    assertEquals(0, client.getLabelItemsCalls, "label auth failure should stop before item load");
  }

  private void testInjectedWitClientIsUsedByQueryWorkItems() throws Exception {
    CountingTfvcClient tfvc = new CountingTfvcClient();
    CountingWitClient wit = new CountingWitClient();
    wit.queryIds.add(Integer.valueOf(102));
    wit.queryIds.add(Integer.valueOf(101));
    wit.itemsById.put(Integer.valueOf(101), workItem(101, "Fix unicode Файл", "Active", "Bug", "Owner Display"));
    wit.itemsById.put(Integer.valueOf(102), workItem(102, "Second", "Closed", "Task", "DOMAIN\\owner"));

    List<WorkItem> result = server(tfvc, wit).queryWorkItems(workItemQueryState("Active"), null, "work items");

    assertEquals(2, result.size(), "work item query result count");
    assertEquals(1, wit.queryByWiqlCalls, "WIQL query calls");
    assertEquals(1, wit.getWorkItemsBatchCalls, "WIT batch calls");
    assertTrue(wit.wiqlQueries.get(0).contains("[System.State] = 'Active'"), "WIQL state filter");
    assertEquals(101, result.get(0).getId(), "work items sorted id first");
    assertEquals("Owner Display", result.get(0).getAssignedTo(), "work item assigned display");
    assertEquals("Fix unicode Файл", result.get(0).getTitle(), "work item unicode title");
    assertEquals(WorkItemState.ACTIVE, result.get(0).getState(), "work item state");
    assertEquals(WorkItemType.BUG, result.get(0).getType(), "work item type");
  }

  private void testAllMyUsesMeMacroThroughRuntimeQuery() throws Exception {
    CountingWitClient wit = new CountingWitClient();
    wit.queryIds.add(Integer.valueOf(17));
    wit.itemsById.put(Integer.valueOf(17), workItem(17, "Mine", "Active", "Task", "Owner"));

    List<WorkItem> result = WorkItemsQuery.AllMy.queryWorkItems(
        new TestServerInfo(server(new CountingTfvcClient(), wit)), null, "work items");

    assertEquals(1, result.size(), "AllMy result count");
    assertEquals(1, wit.queryByWiqlCalls, "AllMy WIQL calls");
    assertEquals(1, wit.getWorkItemsBatchCalls, "AllMy batch calls");
    assertTrue(wit.wiqlQueries.get(0).contains("[System.AssignedTo] = @Me"), "AllMy should use @Me");
    assertTrue(!wit.wiqlQueries.get(0).contains("'@Me'"), "AllMy @Me must not be quoted");
    assertTrue(!wit.wiqlQueries.get(0).contains("Owner Display"), "AllMy should not use display-name lookup");
  }

  private void testAllMyActiveUsesMeMacroThroughRuntimeQuery() throws Exception {
    CountingWitClient wit = new CountingWitClient();
    wit.queryIds.add(Integer.valueOf(18));
    wit.itemsById.put(Integer.valueOf(18), workItem(18, "Mine Active", "Active", "Task", "Owner"));

    List<WorkItem> result = WorkItemsQuery.AllMyActive.queryWorkItems(
        new TestServerInfo(server(new CountingTfvcClient(), wit)), null, "work items");

    assertEquals(1, result.size(), "AllMyActive result count");
    assertEquals(1, wit.queryByWiqlCalls, "AllMyActive WIQL calls");
    assertEquals(1, wit.getWorkItemsBatchCalls, "AllMyActive batch calls");
    assertEquals("SELECT [System.Id] FROM WorkItems WHERE [System.AssignedTo] = @Me AND [System.State] = 'Active' ORDER BY [System.Id]",
        wit.wiqlQueries.get(0), "AllMyActive exact WIQL");
  }

  private void testQueryWorkItemsZeroIdsSkipsBatch() throws Exception {
    CountingTfvcClient tfvc = new CountingTfvcClient();
    CountingWitClient wit = new CountingWitClient();

    List<WorkItem> result = server(tfvc, wit).queryWorkItems(workItemQueryState("Active"), null, "work items");

    assertEquals(0, result.size(), "empty work item query result count");
    assertEquals(1, wit.queryByWiqlCalls, "empty WIQL calls");
    assertEquals(0, wit.getWorkItemsBatchCalls, "empty query should skip batch hydration");
  }

  private void testQueryWorkItemsOneAndExactBoundaryBatchCounts() throws Exception {
    CountingTfvcClient tfvc = new CountingTfvcClient();
    CountingWitClient one = new CountingWitClient();
    one.queryIds.add(Integer.valueOf(1));
    one.itemsById.put(Integer.valueOf(1), workItem(1, "One", "Active", "Task", "Owner"));

    List<WorkItem> oneResult = server(tfvc, one).queryWorkItems(workItemQueryAll(), null, "work items");

    assertEquals(1, oneResult.size(), "single work item result count");
    assertEquals(1, one.getWorkItemsBatchCalls, "single work item batch calls");
    assertEquals(1, one.batchSizes.get(0), "single work item batch size");
    assertTrue(one.batchFields.get(0).contains(WorkItemField.TITLE.getSerialized()), "single batch requested title");
    assertEquals("None", one.batchExpands.get(0), "single batch expand");
    assertEquals("Omit", one.batchErrorPolicies.get(0), "single batch error policy");

    CountingWitClient boundary = new CountingWitClient();
    for (int i = 0; i < 200; i++) {
      int id = i + 1;
      boundary.queryIds.add(Integer.valueOf(id));
      boundary.itemsById.put(Integer.valueOf(id), workItem(id, "Work " + id, "Active", "Task", "Owner"));
    }

    List<WorkItem> boundaryResult = server(new CountingTfvcClient(), boundary)
        .queryWorkItems(workItemQueryAll(), null, "work items");

    assertEquals(200, boundaryResult.size(), "exact boundary result count");
    assertEquals(1, boundary.getWorkItemsBatchCalls, "exact boundary batch calls");
    assertEquals(200, boundary.batchSizes.get(0), "exact boundary batch size");
  }

  private void testQueryWorkItemsBoundaryBatchCounts() throws Exception {
    CountingTfvcClient tfvc = new CountingTfvcClient();
    CountingWitClient wit = new CountingWitClient();
    for (int i = 0; i < 201; i++) {
      int id = i + 1;
      wit.queryIds.add(Integer.valueOf(id));
      wit.itemsById.put(Integer.valueOf(id), workItem(id, "Work " + id, "Active", "Task", "Owner"));
    }

    List<WorkItem> result = server(tfvc, wit).queryWorkItems(workItemQueryAll(), null, "work items");

    assertEquals(201, result.size(), "boundary work item result count");
    assertEquals(1, wit.queryByWiqlCalls, "boundary WIQL calls");
    assertEquals(2, wit.getWorkItemsBatchCalls, "boundary batch calls");
    assertEquals(200, wit.batchSizes.get(0), "boundary first batch size");
    assertEquals(1, wit.batchSizes.get(1), "boundary second batch size");
    assertEquals("Omit", wit.batchErrorPolicies.get(0), "boundary error policy");
  }

  private void testQueryWorkItemsChunksBatchBy200() throws Exception {
    CountingTfvcClient tfvc = new CountingTfvcClient();
    CountingWitClient wit = new CountingWitClient();
    for (int i = 0; i < 250; i++) {
      int id = i + 1;
      wit.queryIds.add(Integer.valueOf(id));
      wit.itemsById.put(Integer.valueOf(id), workItem(id, "Work " + id, "Active", "Task", "Owner"));
    }

    List<WorkItem> result = server(tfvc, wit).queryWorkItems(workItemQueryAll(), null, "work items");

    assertEquals(250, result.size(), "chunked work item result count");
    assertEquals(1, wit.queryByWiqlCalls, "chunked WIQL calls");
    assertEquals(2, wit.getWorkItemsBatchCalls, "chunked batch calls");
    assertEquals(200, wit.batchSizes.get(0), "first batch size");
    assertEquals(50, wit.batchSizes.get(1), "second batch size");
  }

  private void testQueryWorkItemsAuthFailureDoesNotFallback() throws Exception {
    CountingTfvcClient tfvc = new CountingTfvcClient();
    CountingWitClient wit = new CountingWitClient();
    wit.queryException = new WitHttpException(403, URI.create("https://example.invalid/_apis/wit/wiql"),
        "{\"message\":\"denied token=secret\"}");
    try {
      server(tfvc, wit).queryWorkItems(workItemQueryState("Active"), null, "work items");
      fail("403 WIT query failure should not fallback to legacy success");
    } catch (TfsException expected) {
      assertTrue(expected.getMessage().contains("status=403"), "403 WIT query should be surfaced");
    }
    assertEquals(1, wit.queryByWiqlCalls, "WIT auth failure query calls");
    assertEquals(0, wit.getWorkItemsBatchCalls, "WIT auth failure should stop before batch");

    CountingWitClient unauthorized = new CountingWitClient();
    unauthorized.queryException = new WitHttpException(401, URI.create("https://example.invalid/_apis/wit/wiql"),
        "{\"message\":\"denied token=secret\"}");
    try {
      server(new CountingTfvcClient(), unauthorized).queryWorkItems(workItemQueryState("Active"), null, "work items");
      fail("401 WIT query failure should not fallback to legacy success");
    } catch (TfsException expected) {
      assertTrue(expected.getMessage().contains("status=401"), "401 WIT query should be surfaced");
    }
    assertEquals(1, unauthorized.queryByWiqlCalls, "WIT 401 query calls");
    assertEquals(0, unauthorized.getWorkItemsBatchCalls, "WIT 401 should stop before batch");
  }

  private void testQueryWorkItemsBatchAuthFailureDoesNotFallback() throws Exception {
    CountingWitClient wit = new CountingWitClient();
    wit.queryIds.add(Integer.valueOf(101));
    wit.batchException = new WitHttpException(403, URI.create("https://example.invalid/_apis/wit/workitemsbatch"),
        "{\"message\":\"denied token=secret\"}");
    try {
      server(new CountingTfvcClient(), wit).queryWorkItems(workItemQueryState("Active"), null, "work items");
      fail("403 WIT batch failure should not fallback to legacy success");
    } catch (TfsException expected) {
      assertTrue(expected.getMessage().contains("status=403"), "403 WIT batch should be surfaced");
    }
    assertEquals(1, wit.queryByWiqlCalls, "WIT batch auth query calls");
    assertEquals(1, wit.getWorkItemsBatchCalls, "WIT batch auth batch calls");
  }

  private void testEntraWitUnsupportedQueryDoesNotFallbackToLegacySoap() throws Exception {
    CountingWitClient wit = new CountingWitClient();
    try {
      server(new CountingTfvcClient(), wit, TfvcAuthMode.ENTRA_OAUTH)
          .queryWorkItems(workItemQueryUnsupportedField(), null, "work items");
      fail("unsupported WIT query with Entra auth should not fall back to legacy SOAP");
    } catch (TfsException expected) {
      assertTrue(expected.getMessage().contains("Microsoft Entra"), "Entra unsupported query should be explicit");
    }
    assertEquals(0, wit.queryByWiqlCalls, "unsupported query should stop before WIT REST call");
  }

  private void testEntraAnnotationFallbacksAreBlockedBeforeSoapSourceGuard() throws Exception {
    String source = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/ModernTfvcVersionControlServer.java");
    assertAnnotationFallbackBlocked(source, "queryAnnotations", "query annotations");
    assertAnnotationFallbackBlocked(source, "createAnnotation", "create annotation");
    assertAnnotationFallbackBlocked(source, "deleteAnnotation", "delete annotation");
  }

  private void testEntraWorkspaceAndCheckinNoteFallbacksAreBlockedBeforeSoapSourceGuard() throws Exception {
    String source = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/ModernTfvcVersionControlServer.java");
    assertAnnotationFallbackBlocked(source, "queryWorkspaces", "query workspaces");
    assertAnnotationFallbackBlocked(source, "queryCheckinNoteDefinition", "query check-in note definition");
  }

  private void testEntraLocalWorkspaceLookupIsGuardedBeforeSoapSourceGuard() throws Exception {
    String source = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/ModernTfvcVersionControlServer.java");
    assertContains(source, "legacyFallbackBlockedReason != null",
        "extended-item local workspace resolution should pass Entra guard state into workspace lookup");
    String body = requireMethodBody(source, "findWorkspace");
    assertWorkspaceLookupGuardBeforeSoap(body);
  }

  private void testQueryWorkItemsNonFlatResultIsUnsupported() throws Exception {
    CountingTfvcClient tfvc = new CountingTfvcClient();
    CountingWitClient wit = new CountingWitClient();
    wit.queryType = "oneHop";
    try {
      server(tfvc, wit).queryWorkItemsByWiql("SELECT [System.Id] FROM WorkItems", null, "work items");
      fail("non-flat WIT query should be unsupported by read-only bridge");
    } catch (org.jetbrains.tfsIntegration.wit.WitUnsupportedOperationException expected) {
      assertTrue(expected.getMessage().contains("flat"), "non-flat unsupported reason");
    }
    assertEquals(1, wit.queryByWiqlCalls, "non-flat WIQL calls");
    assertEquals(0, wit.getWorkItemsBatchCalls, "non-flat query should not hydrate");
  }

  private void testQueryWorkItemsTreeResultIsUnsupported() throws Exception {
    CountingWitClient wit = new CountingWitClient();
    wit.queryType = "tree";
    try {
      server(new CountingTfvcClient(), wit).queryWorkItemsByWiql("SELECT [System.Id] FROM WorkItemLinks", null,
          "work items");
      fail("tree WIT query should be unsupported by flat read-only bridge");
    } catch (org.jetbrains.tfsIntegration.wit.WitUnsupportedOperationException expected) {
      assertTrue(expected.getMessage().contains("flat"), "tree unsupported reason");
    }
    assertEquals(1, wit.queryByWiqlCalls, "tree WIQL calls");
    assertEquals(0, wit.getWorkItemsBatchCalls, "tree query should not hydrate through flat bridge");
  }

  private void testRelationHydratorSkipsBatchForNoRelations() throws Exception {
    CountingWitClient wit = new CountingWitClient();
    WitQueryResult queryResult = relationResult("tree", new ArrayList<WitWorkItemRelation>());

    WitRelationQueryHydrator.HydratedResult hydrated = WitRelationQueryHydrator.hydrate(wit, queryResult);

    assertEquals(0, hydrated.getRequestedIds().size(), "empty relation query requested ids");
    assertEquals(0, hydrated.getWorkItems().size(), "empty relation query hydrated items");
    assertEquals(0, wit.getWorkItemsBatchCalls, "empty relation query skips batch");
  }

  private void testRelationHydratorBatchesUniqueIdsAndPreservesRelations() throws Exception {
    CountingWitClient wit = new CountingWitClient();
    wit.itemsById.put(Integer.valueOf(101), workItem(101, "Parent", "Active", "Task", "Owner"));
    wit.itemsById.put(Integer.valueOf(102), workItem(102, "Child", "Active", "Task", "Owner"));
    List<WitWorkItemRelation> relations = new ArrayList<WitWorkItemRelation>();
    relations.add(relation(0, null, 101));
    relations.add(relation(1, 101, 102));
    relations.add(relation(2, 101, 102));

    WitRelationQueryHydrator.HydratedResult hydrated =
        WitRelationQueryHydrator.hydrate(wit, relationResult("tree", relations));

    assertEquals(1, wit.getWorkItemsBatchCalls, "relation unique ids use one batch");
    assertEquals(2, wit.batchSizes.get(0), "relation unique id batch size");
    assertEquals(Integer.valueOf(101), hydrated.getRequestedIds().get(0), "relation first requested id");
    assertEquals(Integer.valueOf(102), hydrated.getRequestedIds().get(1), "relation second requested id");
    assertEquals(3, hydrated.getQueryResult().getWorkItemRelations().size(), "relation duplicate rows preserved");
    assertEquals(0, hydrated.getQueryResult().getWorkItemRelations().get(0).getSourceIdOrRoot(),
        "relation root source compatibility value");
    assertEquals(2, hydrated.getWorkItems().size(), "relation hydrated item count");
    assertEquals(0, hydrated.getMissingIds().size(), "relation missing ids");
  }

  private void testRelationHydratorBoundaryBatchCounts() throws Exception {
    CountingWitClient wit = new CountingWitClient();
    List<WitWorkItemRelation> relations = new ArrayList<WitWorkItemRelation>();
    for (int i = 1; i <= 201; i++) {
      relations.add(relation(i - 1, null, i));
      wit.itemsById.put(Integer.valueOf(i), workItem(i, "Work " + i, "Active", "Task", "Owner"));
    }

    WitRelationQueryHydrator.HydratedResult hydrated =
        WitRelationQueryHydrator.hydrate(wit, relationResult("tree", relations));

    assertEquals(201, hydrated.getRequestedIds().size(), "relation boundary requested ids");
    assertEquals(201, hydrated.getQueryResult().getWorkItemRelations().size(), "relation boundary rows preserved");
    assertEquals(2, wit.getWorkItemsBatchCalls, "relation boundary batch calls");
    assertEquals(200, wit.batchSizes.get(0), "relation boundary first batch size");
    assertEquals(1, wit.batchSizes.get(1), "relation boundary second batch size");
  }

  private void testRelationHydratorReportsMissingEndpointIds() throws Exception {
    CountingWitClient wit = new CountingWitClient();
    wit.itemsById.put(Integer.valueOf(102), workItem(102, "Child", "Active", "Task", "Owner"));
    List<WitWorkItemRelation> relations = new ArrayList<WitWorkItemRelation>();
    relations.add(relation(0, null, 101));
    relations.add(relation(1, 101, 102));

    WitRelationQueryHydrator.HydratedResult hydrated =
        WitRelationQueryHydrator.hydrate(wit, relationResult("tree", relations));

    assertEquals(1, wit.getWorkItemsBatchCalls, "missing endpoint relation still uses one batch");
    assertEquals(2, wit.batchSizes.get(0), "missing endpoint requested source and target");
    assertEquals(2, hydrated.getRequestedIds().size(), "missing endpoint requested ids");
    assertEquals(1, hydrated.getMissingIds().size(), "missing endpoint count");
    assertEquals(Integer.valueOf(101), hydrated.getMissingIds().get(0), "missing endpoint id");
    assertEquals(2, hydrated.getQueryResult().getWorkItemRelations().size(),
        "missing endpoint relation rows remain separate from hydration result");
  }

  private void testRelationHydratorAuthFailureDoesNotFallback() throws Exception {
    CountingWitClient wit = new CountingWitClient();
    wit.batchException = new WitHttpException(403, URI.create("https://example.invalid/_apis/wit/workitemsbatch"),
        "{\"message\":\"denied token=secret\"}");
    List<WitWorkItemRelation> relations = new ArrayList<WitWorkItemRelation>();
    relations.add(relation(0, null, 101));

    try {
      WitRelationQueryHydrator.hydrate(wit, relationResult("tree", relations));
      fail("relation hydration 403 should not fallback to legacy success");
    } catch (WitHttpException expected) {
      assertEquals(403, expected.getStatusCode(), "relation hydration 403 status");
    }
    assertEquals(1, wit.getWorkItemsBatchCalls, "relation hydration auth failure batch calls");
  }

  private void testRelationUiMapperTreeRowsPreserveRootOrderAndDuplicates() throws Exception {
    List<WitWorkItemRelation> relations = new ArrayList<WitWorkItemRelation>();
    relations.add(relation(0, null, 101));
    relations.add(relation(1, 101, 102));
    relations.add(relation(2, 101, 102));

    List<WorkItemRelationRow> rows = WitRelationUiMapper.toUiRows(relationResult("tree", relations));

    assertEquals(3, rows.size(), "tree relation rows should preserve row count");
    assertEquals(0, rows.get(0).getSourceId(), "tree null source maps to root source 0");
    assertEquals(101, rows.get(0).getTargetId(), "tree root target preserved");
    assertEquals(101, rows.get(1).getSourceId(), "tree edge source preserved");
    assertEquals(102, rows.get(1).getTargetId(), "tree edge target preserved");
    assertEquals(101, rows.get(2).getSourceId(), "tree duplicate source preserved");
    assertEquals(102, rows.get(2).getTargetId(), "tree duplicate target preserved");
    assertEquals(1, rows.get(1).getIndex(), "tree original relation index preserved");
    assertTrue(!rows.get(1).isSyntheticRoot(), "tree real edge must not be synthetic");
    assertTrue(rows.get(0).isRawSourceWasNull(), "tree root row records raw null source");
  }

  private void testRelationUiMapperOneHopRowsAddSyntheticRootsAndSort() throws Exception {
    List<WitWorkItemRelation> relations = new ArrayList<WitWorkItemRelation>();
    relations.add(relation(0, 200, 201));
    relations.add(relation(1, 101, 103));
    relations.add(relation(2, 101, 102));
    relations.add(relation(3, 300, 0));

    List<WorkItemRelationRow> rows = WitRelationUiMapper.toUiRows(relationResult("oneHop", relations));

    assertEquals(5, rows.size(), "one-hop rows include synthetic roots and skip target 0");
    assertRow(rows.get(0), 0, 101, true, "one-hop first synthetic root");
    assertRow(rows.get(1), 101, 102, false, "one-hop sorted first edge");
    assertRow(rows.get(2), 101, 103, false, "one-hop sorted second edge");
    assertRow(rows.get(3), 0, 200, true, "one-hop second synthetic root");
    assertRow(rows.get(4), 200, 201, false, "one-hop sorted third edge");
    assertEquals("System.LinkTypes.Hierarchy-Forward", rows.get(1).getRel(), "one-hop relation rel preserved");
  }

  private void testRelationFixtureOneHopAliasAddsSyntheticRootsAndRendersTable() throws Exception {
    WitQueryResult queryResult = WitRelationFixtureSupport.queryResult("one-hop/basic-root-edge.json");
    List<WorkItemRelationRow> rows = WitRelationUiMapper.toUiRows(queryResult);

    assertEquals(5, rows.size(), "fixture one-hop rows include synthetic roots and skip target 0");
    assertRow(rows.get(0), 0, 101, true, "fixture one-hop first synthetic root");
    assertRow(rows.get(1), 101, 102, false, "fixture one-hop sorted first child");
    assertRow(rows.get(2), 101, 103, false, "fixture one-hop sorted second child");
    assertRow(rows.get(3), 0, 200, true, "fixture one-hop second synthetic root");
    assertRow(rows.get(4), 200, 201, false, "fixture one-hop sorted third child");

    WorkItemsCheckinParameters parameters = new WorkItemsCheckinParameters();
    parameters.update(WorkItemsQueryResult.withRelationRows(workItemsFromFixture(101, 102, 103, 200, 201), rows));
    DefaultMutableTreeNode root = renderWorkItemsTable(parameters);

    assertEquals(2, root.getChildCount(), "fixture one-hop table root count");
    DefaultMutableTreeNode firstRoot = (DefaultMutableTreeNode) root.getChildAt(0);
    assertEquals(101, ((WorkItem) firstRoot.getUserObject()).getId(), "fixture one-hop first root id");
    assertEquals(2, firstRoot.getChildCount(), "fixture one-hop first root children");
    assertEquals(102, ((WorkItem) ((DefaultMutableTreeNode) firstRoot.getChildAt(0)).getUserObject()).getId(),
        "fixture one-hop first rendered child");
    assertEquals(103, ((WorkItem) ((DefaultMutableTreeNode) firstRoot.getChildAt(1)).getUserObject()).getId(),
        "fixture one-hop second rendered child");
    DefaultMutableTreeNode secondRoot = (DefaultMutableTreeNode) root.getChildAt(1);
    assertEquals(200, ((WorkItem) secondRoot.getUserObject()).getId(), "fixture one-hop second root id");
    assertEquals(1, secondRoot.getChildCount(), "fixture one-hop second root children");
  }

  private void testRelationFixtureTreeDuplicatesRenderThroughTable() throws Exception {
    WitQueryResult queryResult = WitRelationFixtureSupport.queryResult("tree/root-duplicates.json");
    List<WorkItemRelationRow> rows = WitRelationUiMapper.toUiRows(queryResult);

    assertEquals(4, rows.size(), "fixture tree relation rows preserve duplicates");
    assertRow(rows.get(0), 0, 301, false, "fixture tree root row");
    assertRow(rows.get(1), 301, 302, false, "fixture tree first duplicate");
    assertRow(rows.get(2), 301, 302, false, "fixture tree second duplicate");
    assertRow(rows.get(3), 302, 303, false, "fixture tree grandchild");

    WorkItemsCheckinParameters parameters = new WorkItemsCheckinParameters();
    parameters.update(WorkItemsQueryResult.withRelationRows(workItemsFromFixture(301, 302, 303), rows));
    DefaultMutableTreeNode root = renderWorkItemsTable(parameters);

    assertEquals(1, root.getChildCount(), "fixture tree root count");
    DefaultMutableTreeNode parent = (DefaultMutableTreeNode) root.getChildAt(0);
    assertEquals(301, ((WorkItem) parent.getUserObject()).getId(), "fixture tree root item id");
    assertEquals(2, parent.getChildCount(), "fixture tree duplicate child rows are rendered");
    assertEquals(302, ((WorkItem) ((DefaultMutableTreeNode) parent.getChildAt(0)).getUserObject()).getId(),
        "fixture tree first duplicate rendered id");
    assertEquals(302, ((WorkItem) ((DefaultMutableTreeNode) parent.getChildAt(1)).getUserObject()).getId(),
        "fixture tree second duplicate rendered id");
    assertEquals(1, ((DefaultMutableTreeNode) parent.getChildAt(0)).getChildCount(),
        "fixture tree first duplicate keeps grandchild hierarchy");
  }

  private void testRelationFixtureCustomRelPreservedWithoutLegacyFields() throws Exception {
    WitQueryResult queryResult = WitRelationFixtureSupport.queryResult("one-hop/custom-link-non-ascii.json");
    List<WorkItemRelationRow> rows = WitRelationUiMapper.toUiRows(queryResult);

    assertEquals(2, rows.size(), "fixture custom one-hop synthetic plus edge");
    assertRow(rows.get(0), 0, 401, true, "fixture custom synthetic root");
    assertRow(rows.get(1), 401, 402, false, "fixture custom edge");
    assertEquals("Custom.LinkTypes.Blocked-Forward", rows.get(1).getRel(), "fixture custom relation rel preserved");
    assertEquals("https://example.invalid/_apis/wit/workItems/401/relations/402", rows.get(1).getUrl(),
        "fixture custom relation url preserved");

    WorkItemsCheckinParameters parameters = new WorkItemsCheckinParameters();
    parameters.update(WorkItemsQueryResult.withRelationRows(workItemsFromFixture(401, 402), rows));
    DefaultMutableTreeNode root = renderWorkItemsTable(parameters);
    DefaultMutableTreeNode parent = (DefaultMutableTreeNode) root.getChildAt(0);
    assertEquals("Блокер 401", ((WorkItem) parent.getUserObject()).getTitle(),
        "fixture custom relation unicode title rendered");
    assertEquals("Зависимость 402",
        ((WorkItem) ((DefaultMutableTreeNode) parent.getChildAt(0)).getUserObject()).getTitle(),
        "fixture custom relation unicode child title rendered");
  }

  private void testRelationFixtureMalformedRowsAreUnsupported() throws Exception {
    try {
      WitRelationFixtureSupport.queryResult("malformed/missing-source-id.json");
      fail("fixture relation source without id should fail during parsing");
    } catch (IllegalArgumentException expected) {
      assertTrue(expected.getMessage().contains("endpoint id"), "fixture missing source id error");
    }

    WitQueryResult negativeTarget = WitRelationFixtureSupport.queryResult("malformed/negative-target.json");
    try {
      WitRelationUiMapper.toUiRows(negativeTarget);
      fail("fixture negative target should be unsupported by UI mapper");
    } catch (WitUnsupportedOperationException expected) {
      assertTrue(expected.getMessage().contains("target id"), "fixture negative target error");
    }
  }

  private void testWorkItemsQueryResultSupportsModernRelationRows() {
    List<WorkItem> items = new ArrayList<WorkItem>();
    items.add(new WorkItem(101, "Owner", WorkItemState.ACTIVE, "Parent", 1, WorkItemType.TASK, "New"));
    List<WorkItemRelationRow> rows = new ArrayList<WorkItemRelationRow>();
    rows.add(WorkItemRelationRow.root(101, 0, true));

    WorkItemsQueryResult flat = new WorkItemsQueryResult(items);
    assertTrue(flat.getLinks() == null, "flat result should not expose legacy links");
    assertTrue(!flat.hasRelationRows(), "flat result should not be relation-classified");

    WorkItemsQueryResult modern = WorkItemsQueryResult.withRelationRows(items, rows);
    assertEquals(1, modern.getWorkItems().size(), "modern relation result keeps work items");
    assertTrue(modern.getLinks() == null, "modern relation result must not manufacture legacy links");
    assertTrue(modern.hasRelationRows(), "modern relation result should be relation-classified");
    assertEquals(1, modern.getRelationRows().size(), "modern relation rows preserved");
  }

  private void testWorkItemsCheckinParametersPreservesActionsAndRelationRows() {
    WorkItem item = new WorkItem(101, "Owner", WorkItemState.ACTIVE, "Parent", 1, WorkItemType.TASK, "New");
    List<WorkItem> items = Collections.singletonList(item);
    List<WorkItemRelationRow> rows = Collections.singletonList(WorkItemRelationRow.root(101, 0, true));

    WorkItemsCheckinParameters parameters = new WorkItemsCheckinParameters();
    parameters.update(WorkItemsQueryResult.withRelationRows(items, rows));
    assertTrue(parameters.hasRelationRows(), "check-in parameters should carry modern relation rows for display");
    assertEquals(1, parameters.getRelationRows().size(), "check-in parameters relation row count");
    assertTrue(parameters.getLinks() == null, "modern relation parameters should not expose legacy links");

    parameters.setAction(item, CheckinWorkItemAction.Associate);
    WorkItemsCheckinParameters copy = parameters.createCopy();
    assertEquals(CheckinWorkItemAction.Associate, copy.getAction(item), "check-in action map copied unchanged");
    assertEquals(1, copy.getRelationRows().size(), "relation rows copied with check-in parameters");
  }

  private void testWorkItemsTableModelRendersModernRelationRows() throws Exception {
    WorkItem parent = new WorkItem(101, "Owner", WorkItemState.ACTIVE, "Parent", 1, WorkItemType.TASK, "New");
    WorkItem child = new WorkItem(102, "Owner", WorkItemState.ACTIVE, "Child", 1, WorkItemType.TASK, "New");
    WorkItem sibling = new WorkItem(103, "Owner", WorkItemState.ACTIVE, "Sibling", 1, WorkItemType.TASK, "New");
    List<WorkItem> items = new ArrayList<WorkItem>();
    items.add(parent);
    items.add(child);
    items.add(sibling);
    List<WorkItemRelationRow> rows = new ArrayList<WorkItemRelationRow>();
    rows.add(WorkItemRelationRow.root(101, 0, true));
    rows.add(new WorkItemRelationRow(101, 102, "System.LinkTypes.Hierarchy-Forward", 1, false, false, null));
    rows.add(new WorkItemRelationRow(101, 103, "System.LinkTypes.Hierarchy-Forward", 2, false, false, null));

    WorkItemsCheckinParameters relationParameters = new WorkItemsCheckinParameters();
    relationParameters.update(WorkItemsQueryResult.withRelationRows(items, rows));
    DefaultMutableTreeNode root = renderWorkItemsTable(relationParameters);

    assertEquals(1, root.getChildCount(), "modern relation tree root child count");
    DefaultMutableTreeNode parentNode = (DefaultMutableTreeNode) root.getChildAt(0);
    assertEquals(101, ((WorkItem) parentNode.getUserObject()).getId(), "modern relation root child id");
    assertEquals(2, parentNode.getChildCount(), "modern relation child count");
    assertEquals(102, ((WorkItem) ((DefaultMutableTreeNode) parentNode.getChildAt(0)).getUserObject()).getId(),
        "modern relation first child id");
    assertEquals(103, ((WorkItem) ((DefaultMutableTreeNode) parentNode.getChildAt(1)).getUserObject()).getId(),
        "modern relation second child id");

    WorkItemsCheckinParameters flatParameters = new WorkItemsCheckinParameters();
    flatParameters.update(new WorkItemsQueryResult(items));
    assertEquals(3, renderWorkItemsTable(flatParameters).getChildCount(), "flat table behavior remains unchanged");

    List<WorkItemRelationRow> links = new ArrayList<WorkItemRelationRow>();
    links.add(WorkItemRelationRow.root(101, 0, true));
    links.add(new WorkItemRelationRow(101, 102, "System.LinkTypes.Hierarchy-Forward", 1, false, false, null));
    links.add(new WorkItemRelationRow(101, 103, "System.LinkTypes.Hierarchy-Forward", 2, false, false, null));
    WorkItemsCheckinParameters legacyParameters = new WorkItemsCheckinParameters();
    legacyParameters.update(new WorkItemsQueryResult(items, links));
    DefaultMutableTreeNode legacyRoot = renderWorkItemsTable(legacyParameters);
    assertEquals(1, legacyRoot.getChildCount(), "legacy link table root child count remains unchanged");
    assertEquals(2, ((DefaultMutableTreeNode) legacyRoot.getChildAt(0)).getChildCount(),
        "legacy link table child count remains unchanged");
  }

  private void testSavedListQueryUsesModernWitBridge() throws Exception {
    CountingTfvcClient tfvc = new CountingTfvcClient();
    CountingWitClient wit = new CountingWitClient();
    wit.queryIds.add(Integer.valueOf(11));
    wit.itemsById.put(Integer.valueOf(11), workItem(11, "Saved query item", "Active", "Task", "Owner"));
    ModernTfvcVersionControlServer modern = server(tfvc, wit);

    SavedQueryDefinitionNode node = new SavedQueryDefinitionNode(
        new TestQueriesTreeContext(new TestServerInfo(modern)),
        savedQuery("Saved Active", "SELECT [System.Id] FROM WorkItems WHERE [System.State] = 'Active'",
            WitSavedQueryKind.FLAT));
    Method runListQuery = SavedQueryDefinitionNode.class.getDeclaredMethod("runListQuery");
    runListQuery.setAccessible(true);
    WorkItemsQueryResult result = (WorkItemsQueryResult) runListQuery.invoke(node);

    assertEquals(1, result.getWorkItems().size(), "saved list query result count");
    assertEquals(11, result.getWorkItems().get(0).getId(), "saved list query item id");
    assertEquals(1, wit.queryByWiqlCalls, "saved list WIQL calls");
    assertEquals(1, wit.getWorkItemsBatchCalls, "saved list batch calls");
    assertTrue(wit.wiqlQueries.get(0).contains("[System.State] = 'Active'"), "saved list raw WIQL");
  }

  private void testSavedLinkTreeQueryTypesRemainLegacyOnly() throws Exception {
    CountingWitClient wit = new CountingWitClient();
    ModernTfvcVersionControlServer modern = server(new CountingTfvcClient(), wit);
    Method isListQuery = SavedQueryDefinitionNode.class.getDeclaredMethod("isListQuery");
    isListQuery.setAccessible(true);

    SavedQueryDefinitionNode listNode = savedQueryNode(modern, WitSavedQueryKind.FLAT);
    SavedQueryDefinitionNode oneHopNode = savedQueryNode(modern, WitSavedQueryKind.ONE_HOP);
    SavedQueryDefinitionNode treeNode = savedQueryNode(modern, WitSavedQueryKind.TREE);

    assertEquals(Boolean.TRUE, isListQuery.invoke(listNode), "saved list query should use flat WIT bridge");
    assertEquals(Boolean.FALSE, isListQuery.invoke(oneHopNode), "saved one-hop query should stay on runLinkQuery");
    assertEquals(Boolean.FALSE, isListQuery.invoke(treeNode), "saved tree query should stay on runLinkQuery");
    assertEquals(0, wit.queryByWiqlCalls, "query type inspection must not call modern WIT bridge for link/tree");
    assertEquals(0, wit.getWorkItemsBatchCalls, "query type inspection must not hydrate link/tree as flat ids");
  }

  private void testSavedLinkRuntimeUsesModernRelationBridge() throws Exception {
    CountingWitClient wit = new CountingWitClient();
    wit.queryType = "tree";
    wit.relationRows.add(relation(0, null, 101));
    wit.relationRows.add(relation(1, 101, 102));
    wit.itemsById.put(Integer.valueOf(101), workItem(101, "Parent", "Active", "Task", "Owner"));
    wit.itemsById.put(Integer.valueOf(102), workItem(102, "Child", "Active", "Task", "Owner"));

    SavedQueryDefinitionNode node = savedQueryNode(server(new CountingTfvcClient(), wit), WitSavedQueryKind.TREE);
    Method runLinkQuery = SavedQueryDefinitionNode.class.getDeclaredMethod("runLinkQuery");
    runLinkQuery.setAccessible(true);
    WorkItemsQueryResult result = (WorkItemsQueryResult) runLinkQuery.invoke(node);

    assertTrue(result.hasRelationRows(), "saved link/tree runtime should return modern relation rows");
    assertTrue(result.getLinks() == null, "saved link/tree modern runtime must not manufacture legacy links");
    assertEquals(2, result.getWorkItems().size(), "saved link/tree hydrated work item count");
    assertEquals(2, result.getRelationRows().size(), "saved link/tree relation row count");
    assertEquals(0, result.getRelationRows().get(0).getSourceId(), "saved link/tree root row source");
    assertEquals(101, result.getRelationRows().get(0).getTargetId(), "saved link/tree root row target");
    assertEquals(1, wit.queryByWiqlCalls, "saved link/tree relation WIQL calls");
    assertEquals(1, wit.getWorkItemsBatchCalls, "saved link/tree relation hydration batch calls");

    String bytecode = classResourceText("org.jetbrains.tfsIntegration.ui.SavedQueryDefinitionNode");

    assertTrue(bytecode.contains("queryWorkItemsByWiql"), "saved flat list path should keep modern WIQL bridge");
    assertTrue(bytecode.contains("runLinkQuery"), "saved link/tree method must remain present");
    assertTrue(bytecode.contains("queryWorkItemRelationsByWiql"),
        "saved link/tree runtime should call modern relation bridge for supported cases");
    assertTrue(!bytecode.contains("runLinkQueryLegacy"),
        "saved link/tree runtime should not keep legacy WIT fallback");
    assertTrue(!bytecode.contains("WorkItemClient"), "saved link/tree path must not reference legacy WIT client");
    assertTrue(!bytecode.contains("queryhierarchy/QueryDefinition"),
        "saved query definition node must use source-owned query DTOs");
  }

  private void testSavedLinkRuntimeUsesFixtureRelationBridge() throws Exception {
    CountingWitClient wit = new CountingWitClient();
    WitQueryResult fixture = WitRelationFixtureSupport.queryResult("tree/root-duplicates.json");
    wit.queryType = fixture.getQueryType();
    wit.relationRows.addAll(fixture.getWorkItemRelations());
    seedWitItems(wit, "hydration/workitemsbatch-non-ascii.json");

    SavedQueryDefinitionNode node = savedQueryNode(server(new CountingTfvcClient(), wit), WitSavedQueryKind.TREE);
    Method runLinkQuery = SavedQueryDefinitionNode.class.getDeclaredMethod("runLinkQuery");
    runLinkQuery.setAccessible(true);
    WorkItemsQueryResult result = (WorkItemsQueryResult) runLinkQuery.invoke(node);

    assertTrue(result.hasRelationRows(), "fixture saved link/tree result should use modern relation rows");
    assertEquals(4, result.getRelationRows().size(), "fixture saved link/tree relation rows");
    assertEquals(3, result.getWorkItems().size(), "fixture saved link/tree unique hydrated work items");
    assertTrue(result.getLinks() == null, "fixture saved link/tree must not manufacture legacy WorkItemLinkInfo links");
    assertEquals(1, wit.queryByWiqlCalls, "fixture saved link/tree WIQL call count");
    assertEquals(1, wit.getWorkItemsBatchCalls, "fixture saved link/tree hydration batch count");
    assertEquals(3, wit.batchSizes.get(0), "fixture saved link/tree unique hydration ids");

    WorkItemsCheckinParameters parameters = new WorkItemsCheckinParameters();
    parameters.update(result);
    DefaultMutableTreeNode root = renderWorkItemsTable(parameters);
    assertEquals(1, root.getChildCount(), "fixture saved link/tree table root count");
    assertEquals(2, ((DefaultMutableTreeNode) root.getChildAt(0)).getChildCount(),
        "fixture saved link/tree table duplicate children rendered");
  }

  private void testSavedLinkRuntimeAuthFailureDoesNotFallback() throws Exception {
    CountingWitClient wit = new CountingWitClient();
    wit.queryType = "tree";
    wit.queryException = new WitHttpException(403, URI.create("https://example.invalid/_apis/wit/wiql"),
        "{\"message\":\"denied\"}");
    SavedQueryDefinitionNode node = savedQueryNode(server(new CountingTfvcClient(), wit), WitSavedQueryKind.TREE);
    Method runLinkQuery = SavedQueryDefinitionNode.class.getDeclaredMethod("runLinkQuery");
    runLinkQuery.setAccessible(true);

    try {
      runLinkQuery.invoke(node);
      fail("saved link/tree 403 should not fallback to legacy success");
    } catch (InvocationTargetException expected) {
      assertTrue(expected.getCause() instanceof TfsException, "saved link/tree 403 should surface TfsException");
      assertTrue(expected.getCause().getMessage().contains("status=403"),
          "saved link/tree 403 should preserve status in error");
    }
    assertEquals(1, wit.queryByWiqlCalls, "saved link/tree 403 relation WIQL calls");
    assertEquals(0, wit.getWorkItemsBatchCalls, "saved link/tree 403 should stop before hydration");
  }

  private void testSavedLinkRuntime401DoesNotFallback() throws Exception {
    CountingWitClient wit = new CountingWitClient();
    wit.queryType = "tree";
    wit.queryException = new WitHttpException(401, URI.create("https://example.invalid/_apis/wit/wiql"),
        "{\"message\":\"denied\"}");
    SavedQueryDefinitionNode node = savedQueryNode(server(new CountingTfvcClient(), wit), WitSavedQueryKind.TREE);
    Method runLinkQuery = SavedQueryDefinitionNode.class.getDeclaredMethod("runLinkQuery");
    runLinkQuery.setAccessible(true);

    try {
      runLinkQuery.invoke(node);
      fail("saved link/tree 401 should not fallback to legacy success");
    } catch (InvocationTargetException expected) {
      assertTrue(expected.getCause() instanceof TfsException, "saved link/tree 401 should surface TfsException");
      assertTrue(expected.getCause().getMessage().contains("status=401"),
          "saved link/tree 401 should preserve status in error");
    }
    assertEquals(1, wit.queryByWiqlCalls, "saved link/tree 401 relation WIQL calls");
    assertEquals(0, wit.getWorkItemsBatchCalls, "saved link/tree 401 should stop before hydration");
  }

  private void testQueryWorkItemRelationsByWiqlRejectsUnavailableClient() throws Exception {
    ModernTfvcVersionControlServer server = serverWithoutWitClient();
    try {
      server.queryWorkItemRelationsByWiql("SELECT [System.Id] FROM WorkItemLinks", null, "work item relations");
      fail("missing WIT client should be explicit unsupported fallback signal");
    } catch (WitUnsupportedOperationException expected) {
      assertTrue(expected.getMessage().contains("not available"), "missing WIT client unsupported reason");
    }
  }

  private void testQueryWorkItemRelationsByWiqlRejectsBlankWiql() throws Exception {
    CountingWitClient wit = new CountingWitClient();
    try {
      server(new CountingTfvcClient(), wit).queryWorkItemRelationsByWiql("  ", null, "work item relations");
      fail("blank relation WIQL should be explicit unsupported fallback signal");
    } catch (WitUnsupportedOperationException expected) {
      assertTrue(expected.getMessage().contains("blank"), "blank WIQL unsupported reason");
    }
    assertEquals(0, wit.queryByWiqlCalls, "blank WIQL should not call WIT client");
  }

  private void testQueryWorkItemRelationsByWiqlRejectsMissingHydratedIds() throws Exception {
    CountingWitClient wit = new CountingWitClient();
    WitQueryResult fixture = WitRelationFixtureSupport.queryResult("tree/root-duplicates.json");
    wit.queryType = fixture.getQueryType();
    wit.relationRows.addAll(fixture.getWorkItemRelations());
    List<WitWorkItem> items = WitRelationFixtureSupport.workItemsBatch("hydration/workitemsbatch-missing-target.json");
    for (WitWorkItem item : items) {
      wit.itemsById.put(Integer.valueOf(item.getId()), item);
    }

    try {
      server(new CountingTfvcClient(), wit).queryWorkItemRelationsByWiql(
          "SELECT [System.Id] FROM WorkItemLinks", null, "work item relations");
      fail("missing hydrated relation endpoint should be explicit unsupported fallback signal");
    } catch (WitUnsupportedOperationException expected) {
      assertTrue(expected.getMessage().contains("missing work item ids"),
          "missing hydrated endpoint unsupported reason");
    }
    assertEquals(1, wit.queryByWiqlCalls, "missing endpoint WIQL call count");
    assertEquals(1, wit.getWorkItemsBatchCalls, "missing endpoint hydration call count");
  }

  private void testRelationHydratorDoesNotCreateLegacyWorkItemLinkInfo() throws Exception {
    String bytecode = classResourceText("org.jetbrains.tfsIntegration.core.tfs.modern.WitRelationQueryHydrator");

    assertTrue(bytecode.contains("getWorkItemsBatch"), "relation hydrator should batch-hydrate endpoint ids");
    assertTrue(!bytecode.contains("WorkItemLinkInfo"),
        "relation hydrator must not manufacture legacy WorkItemLinkInfo adapter rows");
  }

  private void testSourceOwnedLinkRowsConsumeOnlySourceAndTarget() throws Exception {
    String tableBytecode = classResourceText("org.jetbrains.tfsIntegration.ui.WorkItemsTableModel");

    assertTrue(tableBytecode.contains("getSourceId"), "work item link display should consume source-owned source id");
    assertTrue(tableBytecode.contains("getTargetId"), "work item link display should consume source-owned target id");
    assertTrue(!tableBytecode.contains("getLinkTypeID"), "work item link display should not consume legacy linkTypeId");
    assertTrue(!tableBytecode.contains("isLocked"), "legacy table rendering should not consume locked flag");
    assertTrue(!tableBytecode.contains("WorkItemLinkInfo"),
        "work item link display should not depend on legacy WorkItemLinkInfo");
  }

  private void testCheckinMutationConsumesActionsNotLinkRows() throws Exception {
    String bytecode = classResourceText("org.jetbrains.tfsIntegration.core.TFSCheckinEnvironment$3");

    assertTrue(bytecode.contains("getWorkItemsActions"), "check-in mutation should consume work item action map");
    assertTrue(bytecode.contains("updateWorkItemsAfterCheckin"), "legacy post-check-in work item update remains present");
    assertTrue(!bytecode.contains("getLinks"), "check-in mutation should not consume saved-query link rows");
    assertTrue(!bytecode.contains("WorkItemLinkInfo"), "check-in mutation should not consume WorkItemLinkInfo rows");
  }

  private void testSavedLinkResultContractPreservesSourceOwnedLinks() {
    List<WorkItem> items = new ArrayList<WorkItem>();
    items.add(new WorkItem(101, "Owner", WorkItemState.ACTIVE, "Parent", 1, WorkItemType.TASK, "New"));
    items.add(new WorkItem(102, "Owner", WorkItemState.ACTIVE, "Child", 1, WorkItemType.TASK, "New"));
    List<WorkItemRelationRow> links = new ArrayList<WorkItemRelationRow>();
    links.add(WorkItemRelationRow.root(101, 0, true));
    links.add(new WorkItemRelationRow(101, 102, "System.LinkTypes.Hierarchy-Forward", 1, false, false, null));

    WorkItemsQueryResult result = new WorkItemsQueryResult(items, links);
    WorkItemsCheckinParameters parameters = new WorkItemsCheckinParameters();
    parameters.update(result);

    assertEquals(2, parameters.getWorkItems().size(), "saved link query result should keep hydrated work items");
    assertEquals(2, parameters.getLinks().size(), "saved link query result should keep source-owned link rows");
    assertEquals(0, parameters.getLinks().get(0).getSourceId(), "saved tree root source id must be preserved");
    assertEquals(101, parameters.getLinks().get(0).getTargetId(), "saved tree root target id must be preserved");
    assertEquals(101, parameters.getLinks().get(1).getSourceId(), "saved link source id must be preserved");
    assertEquals(102, parameters.getLinks().get(1).getTargetId(), "saved link target id must be preserved");
  }

  private void testWorkItemMutationIsNotOverridden() {
    Method[] methods = ModernTfvcVersionControlServer.class.getDeclaredMethods();
    for (int i = 0; i < methods.length; i++) {
      assertTrue(!"updateWorkItemsAfterCheckin".equals(methods[i].getName()),
          "work item mutation must remain legacy superclass behavior");
    }
  }

  private void assertAnnotationFallbackBlocked(String source, String methodName, String operation) {
    String body = requireMethodBody(source, methodName);
    assertContains(body, "guardTfvcLegacyFallback(\"" + operation + "\"",
        "Modern TFVC " + methodName + " must guard Entra REST-only auth before SOAP fallback");
    assertContains(body, "super." + methodName + "(",
        "Modern TFVC " + methodName + " should preserve non-Entra legacy fallback");
    assertBefore(body, "guardTfvcLegacyFallback", "super." + methodName + "(",
        "Modern TFVC " + methodName + " must guard before calling the SOAP superclass");
  }

  private void assertWorkspaceLookupGuardBeforeSoap(String body) {
    int workstationIndex = body.indexOf("Workstation.getInstance().findWorkspaces(");
    int directGuardIndex = body.indexOf("legacyFallbackBlockedReason");
    int skipGuardIndex = body.indexOf("skipLegacyWorkspaceLookup");
    assertTrue(workstationIndex >= 0, "local workspace lookup should still expose legacy workspace discovery for non-Entra fallback");
    assertTrue((directGuardIndex >= 0 && directGuardIndex < workstationIndex)
            || (skipGuardIndex >= 0 && skipGuardIndex < workstationIndex),
        "local workspace lookup must not touch legacy workspace discovery before an Entra guard or skip flag");
  }

  private ModernTfvcVersionControlServer server(final CountingTfvcClient client) {
    return new ModernTfvcVersionControlServer(URI.create("https://dev.azure.com/example"), beans(), "test",
        new TfvcClientProvider() {
          @Override
          public TfvcClient clientForPath(String serverPath) {
            client.clientForPaths.add(serverPath);
            return client;
          }
        });
  }

  private ModernTfvcVersionControlServer server(final CountingTfvcClient tfvc, final CountingWitClient wit) {
    return server(tfvc, wit, TfvcAuthMode.NONE);
  }

  private ModernTfvcVersionControlServer server(final CountingTfvcClient tfvc,
                                               final CountingWitClient wit,
                                               final TfvcAuthMode witAuthMode) {
    return new ModernTfvcVersionControlServer(URI.create("https://dev.azure.com/example"), beans(), "test",
        new TfvcClientProvider() {
          @Override
          public TfvcClient clientForPath(String serverPath) {
            tfvc.clientForPaths.add(serverPath);
            return tfvc;
          }
        },
        new WitClientProvider() {
          @Override
          public WitClient client() {
            wit.clientCalls++;
            return wit;
          }

          @Override
          public TfvcAuthMode authMode() {
            return witAuthMode;
          }
        });
  }

  private ModernTfvcVersionControlServer serverWithoutWitClient() {
    return new ModernTfvcVersionControlServer(URI.create("https://dev.azure.com/example"), beans(), "test",
        new TfvcClientProvider() {
          @Override
          public TfvcClient clientForPath(String serverPath) {
            return new CountingTfvcClient();
          }
        },
        new WitClientProvider() {
          @Override
          public WitClient client() {
            return null;
          }
        });
  }

  private static SavedQueryDefinitionNode savedQueryNode(ModernTfvcVersionControlServer server,
                                                         WitSavedQueryKind queryType) {
    return new SavedQueryDefinitionNode(
        new TestQueriesTreeContext(new TestServerInfo(server)),
        savedQuery("Saved " + queryType,
            "SELECT [System.Id] FROM " + (queryType.isFlat() ? "WorkItems" : "WorkItemLinks")
                + " WHERE [System.State] = 'Active'",
            queryType));
  }

  private static WitSavedQuery savedQuery(String name, String queryText, WitSavedQueryKind queryType) {
    return new WitSavedQuery(name, name, "Shared Queries/" + name, queryText, restQueryType(queryType), false,
        queryType, Collections.<WitSavedQuery>emptyList());
  }

  private static String restQueryType(WitSavedQueryKind queryType) {
    if (queryType == WitSavedQueryKind.FLAT) {
      return "flat";
    }
    if (queryType == WitSavedQueryKind.ONE_HOP) {
      return "oneHop";
    }
    if (queryType == WitSavedQueryKind.TREE) {
      return "tree";
    }
    return "";
  }

  private static WorkspaceInfo workspace() {
    ServerInfo serverInfo = new ServerInfo(URI.create("https://dev.azure.com/example"), "server-guid", beans());
    return new WorkspaceInfo(serverInfo, "workspace", "owner", "computer", "", Calendar.getInstance(),
        false, "owner", null, 0);
  }

  private static TfsBeansHolder beans() {
    try {
      Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
      Field field = unsafeClass.getDeclaredField("theUnsafe");
      field.setAccessible(true);
      Object unsafe = field.get(null);
      return (TfsBeansHolder) unsafeClass.getMethod("allocateInstance", Class.class)
          .invoke(unsafe, TfsBeansHolder.class);
    } catch (Exception e) {
      throw new IllegalStateException("Cannot allocate test TfsBeansHolder without legacy HTTP dependencies", e);
    }
  }

  private static ItemSpec itemSpec(String path, RecursionType recursionType) {
    return VersionControlServer.createItemSpec(path, recursionType);
  }

  private Map invokeLoadItemsBatch(CountingTfvcClient client, List<String> paths) throws Exception {
    Method loadItemsBatch = ModernTfvcVersionControlServer.class.getDeclaredMethod("loadItemsBatch",
        TfvcClient.class, List.class);
    loadItemsBatch.setAccessible(true);
    return (Map) loadItemsBatch.invoke(server(client), client, paths);
  }

  private VersionControlServer.ExtendedItemsAndPendingChanges invokeTryEnrichStatusMetadata(
      CountingTfvcClient client,
      VersionControlServer.ExtendedItemsAndPendingChanges legacy,
      List itemSpecs) throws Exception {
    Method tryEnrichStatusMetadata = ModernTfvcVersionControlServer.class.getDeclaredMethod(
        "tryEnrichStatusMetadata", VersionControlServer.ExtendedItemsAndPendingChanges.class, List.class);
    tryEnrichStatusMetadata.setAccessible(true);
    return (VersionControlServer.ExtendedItemsAndPendingChanges) tryEnrichStatusMetadata.invoke(
        server(client), legacy, itemSpecs);
  }

  private static FilePath localPath(String path) {
    return new LocalFilePath(path, false);
  }

  private static ExtendedItem extendedItemForStatus(int itemId, FilePath localPath, String serverPath) {
    ExtendedItem item = new ExtendedItem();
    item.setItemid(itemId);
    item.setLocal(VersionControlPath.toTfsRepresentation(localPath));
    item.setLver(7);
    item.setLatest(9);
    item.setType(ItemType.File);
    item.setSitem(serverPath);
    item.setTitem(serverPath);
    item.setChg(change(ChangeType_type0.None));
    return item;
  }

  private static PendingChange pendingChangeForStatus(int itemId, FilePath localPath, String serverPath) {
    PendingChange pendingChange = new PendingChange();
    pendingChange.setItemid(itemId);
    pendingChange.setLocal(VersionControlPath.toTfsRepresentation(localPath));
    pendingChange.setItem(serverPath);
    pendingChange.setType(ItemType.File);
    pendingChange.setChg(change(ChangeType_type0.Rename));
    return pendingChange;
  }

  private static ChangeType change(ChangeType_type0 value) {
    ChangeType changeType = new ChangeType();
    changeType.setChangeType_type0(new ChangeType_type0[] { value });
    return changeType;
  }

  private static TfvcChangesetRef ref(int id) {
    return ref(id, "comment " + id);
  }

  private static TfvcChangesetRef ref(int id, String comment) {
    TfvcIdentity identity = new TfvcIdentity("id", "Tester", "domain\\tester");
    return new TfvcChangesetRef(id, comment, Instant.parse("2024-01-02T03:04:05Z"), identity, identity, null);
  }

  private static TfvcItem item(int itemId, int version, String path, boolean folder) {
    return new TfvcItem(Integer.valueOf(itemId), version, path, folder, 10L, null, 65001, null, null);
  }

  private static TfvcLabel label(String id, String name, String scope, String owner) {
    return new TfvcLabel(id, name, "description", scope, new TfvcIdentity("owner-id", "Owner Display", owner),
        Instant.parse("2024-01-02T03:04:05Z"), "url");
  }

  private static Query_type0E workItemQueryState(String stateName) {
    Expression_type0 expression = new Expression_type0();
    expression.setColumn(WorkItemField.STATE.getSerialized());
    expression.setOperator(OperatorType.equals);
    expression.setString(stateName);
    Query_type0E query = new Query_type0E();
    query.setExpression(expression);
    return query;
  }

  private static Query_type0E workItemQueryAll() {
    Expression_type0 expression = new Expression_type0();
    expression.setColumn(WorkItemField.ID.getSerialized());
    expression.setOperator(OperatorType.equalsGreater);
    expression.setNumber(0);
    Query_type0E query = new Query_type0E();
    query.setExpression(expression);
    return query;
  }

  private static Query_type0E workItemQueryUnsupportedField() {
    Expression_type0 expression = new Expression_type0();
    expression.setColumn(WorkItemField.TITLE.getSerialized());
    expression.setOperator(OperatorType.equals);
    expression.setString("Unsupported");
    Query_type0E query = new Query_type0E();
    query.setExpression(expression);
    return query;
  }

  private static WitWorkItem workItem(int id, String title, String state, String type, String assignedTo) {
    Map<String, Object> fields = new LinkedHashMap<String, Object>();
    fields.put(WorkItemField.ID.getSerialized(), Integer.valueOf(id));
    fields.put(WorkItemField.STATE.getSerialized(), state);
    fields.put(WorkItemField.TITLE.getSerialized(), title);
    fields.put(WorkItemField.REVISION.getSerialized(), Integer.valueOf(1));
    fields.put(WorkItemField.TYPE.getSerialized(), type);
    fields.put(WorkItemField.REASON.getSerialized(), "New");
    Map<String, Object> identity = new LinkedHashMap<String, Object>();
    identity.put("displayName", assignedTo);
    identity.put("uniqueName", assignedTo);
    fields.put(WorkItemField.ASSIGNED_TO.getSerialized(), identity);
    return new WitWorkItem(id, 1, fields, "url/" + id);
  }

  private static List<WorkItem> workItemsFromFixture(int... ids) throws Exception {
    Map<Integer, WitWorkItem> itemsById = new LinkedHashMap<Integer, WitWorkItem>();
    List<WitWorkItem> fixtureItems =
        WitRelationFixtureSupport.workItemsBatch("hydration/workitemsbatch-non-ascii.json");
    for (WitWorkItem item : fixtureItems) {
      itemsById.put(Integer.valueOf(item.getId()), item);
    }
    List<WorkItem> result = new ArrayList<WorkItem>();
    for (int id : ids) {
      WitWorkItem item = itemsById.get(Integer.valueOf(id));
      if (item == null) {
        throw new IllegalArgumentException("Missing fixture work item id " + id);
      }
      result.add(org.jetbrains.tfsIntegration.core.tfs.modern.WitWorkItemMapper.toLegacy(item));
    }
    return result;
  }

  private static void seedWitItems(CountingWitClient wit, String fixturePath) throws Exception {
    List<WitWorkItem> items = WitRelationFixtureSupport.workItemsBatch(fixturePath);
    for (WitWorkItem item : items) {
      wit.itemsById.put(Integer.valueOf(item.getId()), item);
    }
  }

  private static WitQueryResult relationResult(String queryType, List<WitWorkItemRelation> relations) {
    return new WitQueryResult(queryType, "workItemLink", "2024-01-02T03:04:05Z",
        Collections.<WitWorkItemReference>emptyList(), relations);
  }

  private static WitWorkItemRelation relation(int index, Integer sourceId, int targetId) {
    WitWorkItemReference source = sourceId == null
        ? null
        : new WitWorkItemReference(sourceId.intValue(), "url/" + sourceId);
    return new WitWorkItemRelation(index, "System.LinkTypes.Hierarchy-Forward", source,
        new WitWorkItemReference(targetId, "url/" + targetId), null, null);
  }

  private static void assertRow(WorkItemRelationRow row,
                                int sourceId,
                                int targetId,
                                boolean synthetic,
                                String message) {
    if (row.getSourceId() != sourceId || row.getTargetId() != targetId || row.isSyntheticRoot() != synthetic) {
      throw new AssertionError(message + ": expected " + sourceId + "->" + targetId
          + " synthetic=" + synthetic + " actual " + row.getSourceId() + "->" + row.getTargetId()
          + " synthetic=" + row.isSyntheticRoot());
    }
  }

  private static DefaultMutableTreeNode renderWorkItemsTable(WorkItemsCheckinParameters parameters) throws Exception {
    Class<?> modelClass = Class.forName("org.jetbrains.tfsIntegration.ui.WorkItemsTableModel");
    Constructor<?> constructor = modelClass.getDeclaredConstructor(WorkItemsCheckinParameters.class);
    constructor.setAccessible(true);
    Object model = constructor.newInstance(new WorkItemsCheckinParameters());
    Method setContent = modelClass.getDeclaredMethod("setContent", WorkItemsCheckinParameters.class);
    setContent.setAccessible(true);
    setContent.invoke(model, parameters);
    Field rootField = modelClass.getDeclaredField("myRoot");
    rootField.setAccessible(true);
    return (DefaultMutableTreeNode) rootField.get(model);
  }

  private static TFSFileRevision fileRevision(int changeset) {
    return new TFSFileRevision(null, null, changeset, "$/Project/File" + changeset + ".cs", new Date(changeset * 1000L), "comment " + changeset,
        "tester", changeset);
  }

  private static String versionKey(TfvcVersionDescriptor version) {
    if (version == null) {
      return "Latest";
    }
    String value = version.toQueryParameters().get("versionDescriptor.version");
    return value == null ? "Latest" : value;
  }

  private static String itemKey(String path, TfvcVersionDescriptor version) {
    return path + "@" + versionKey(version);
  }

  private void assertEquals(Object expected, Object actual, String message) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      failures.add(message + ": expected=[" + expected + "] actual=[" + actual + "]");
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

  private String requireMethodBody(String source, String methodName) {
    int nameIndex = -1;
    int searchFrom = 0;
    while (true) {
      int candidate = source.indexOf(methodName + "(", searchFrom);
      if (candidate < 0) {
        break;
      }
      int lineStart = source.lastIndexOf('\n', candidate) + 1;
      String prefix = source.substring(lineStart, candidate).trim();
      if (prefix.startsWith("public ")
          || prefix.startsWith("private ")
          || prefix.startsWith("protected ")) {
        nameIndex = candidate;
        break;
      }
      searchFrom = candidate + methodName.length() + 1;
    }
    if (nameIndex < 0) {
      fail("ModernTfvcVersionControlServer is missing method override/source for " + methodName);
      return "";
    }
    int bodyStart = source.indexOf('{', nameIndex);
    if (bodyStart < 0) {
      fail("ModernTfvcVersionControlServer method has no body: " + methodName);
      return "";
    }
    int depth = 0;
    for (int i = bodyStart; i < source.length(); i++) {
      char ch = source.charAt(i);
      if (ch == '{') {
        depth++;
      } else if (ch == '}') {
        depth--;
        if (depth == 0) {
          return source.substring(bodyStart, i + 1);
        }
      }
    }
    fail("ModernTfvcVersionControlServer method body is incomplete: " + methodName);
    return "";
  }

  private void assertContains(String text, String expected, String message) {
    assertTrue(text != null && text.contains(expected), message + ": missing [" + expected + "]");
  }

  private void assertBefore(String text, String first, String second, String message) {
    int firstIndex = text == null ? -1 : text.indexOf(first);
    int secondIndex = text == null ? -1 : text.indexOf(second);
    assertTrue(firstIndex >= 0 && secondIndex >= 0 && firstIndex < secondIndex,
        message + ": expected [" + first + "] before [" + second + "] but indexes were "
            + firstIndex + " and " + secondIndex);
  }

  private static String source(String path) throws IOException {
    return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
  }

  private static String classResourceText(String className) throws IOException {
    String resourceName = "/" + className.replace('.', '/') + ".class";
    InputStream input = ModernTfvcVersionControlServerTestRunner.class.getResourceAsStream(resourceName);
    if (input == null) {
      throw new IOException("Missing class resource: " + resourceName);
    }
    try {
      ByteArrayOutputStream output = new ByteArrayOutputStream();
      byte[] buffer = new byte[4096];
      int read;
      while ((read = input.read(buffer)) >= 0) {
        output.write(buffer, 0, read);
      }
      return new String(output.toByteArray(), StandardCharsets.ISO_8859_1);
    } finally {
      input.close();
    }
  }

  private static Object queryField(TfvcChangesetQuery query, String fieldName) throws Exception {
    Field field = TfvcChangesetQuery.class.getDeclaredField(fieldName);
    field.setAccessible(true);
    return field.get(query);
  }

  private static final class CountingTfvcClient implements TfvcClient {
    private final List<String> clientForPaths = new ArrayList<String>();
    private final Map<String, TfvcItem> itemsByPath = new LinkedHashMap<String, TfvcItem>();
    private final Map<Integer, TfvcChangesetRef> changesetMetadata = new LinkedHashMap<Integer, TfvcChangesetRef>();
    private final Map<Integer, List<TfvcChange>> changesByChangeset = new LinkedHashMap<Integer, List<TfvcChange>>();
    private final Map<String, byte[]> contentByPath = new LinkedHashMap<String, byte[]>();
    private final Map<String, TfvcItem> batchItemsByPath = new LinkedHashMap<String, TfvcItem>();
    private final List<TfvcChangesetQuery> listChangesetQueries = new ArrayList<TfvcChangesetQuery>();
    private final List<Integer> listChangesetsTops = new ArrayList<Integer>();
    private final List<Integer> listChangesetsSkips = new ArrayList<Integer>();
    private final List<String> getItemPaths = new ArrayList<String>();
    private final List<String> getItemKeys = new ArrayList<String>();
    private final List<Boolean> getItemIncludeContent = new ArrayList<Boolean>();
	    private final List<String> getItemContentPaths = new ArrayList<String>();
	    private final List<String> getItemContentKeys = new ArrayList<String>();
	    private final List<String> listItemScopes = new ArrayList<String>();
	    private final List<Page<TfvcItem>> listItemsPages = new ArrayList<Page<TfvcItem>>();
	    private final List<TfvcChangesetRef> changesetRefs = new ArrayList<TfvcChangesetRef>();
    private final List<TfvcLabel> labels = new ArrayList<TfvcLabel>();
    private final Map<String, List<TfvcItem>> labelItemsById = new LinkedHashMap<String, List<TfvcItem>>();
    private final List<String> listLabelScopes = new ArrayList<String>();
    private final List<String> listLabelNames = new ArrayList<String>();
    private final List<String> listLabelOwners = new ArrayList<String>();
    private final List<Integer> listLabelsTops = new ArrayList<Integer>();
    private final List<Integer> listLabelsSkips = new ArrayList<Integer>();
    private final List<String> getLabelItemIds = new ArrayList<String>();
    private final List<Integer> getLabelItemTops = new ArrayList<Integer>();
    private final List<Integer> getLabelItemSkips = new ArrayList<Integer>();
    private final List<Integer> getItemsBatchSizes = new ArrayList<Integer>();
    private final List<List<String>> getItemsBatchPathBatches = new ArrayList<List<String>>();
    private TfvcException getItemException;
    private TfvcException getItemsBatchException;
    private TfvcException getChangesetChangesException;
    private RuntimeException getItemsBatchRuntimeException;
	    private TfvcException listLabelsException;
	    private int getItemCalls;
	    private int getItemContentCalls;
	    private int getItemsBatchCalls;
	    private int listItemsCalls;
	    private int listChangesetsCalls;
    private int getChangesetCalls;
    private int getChangesetChangesCalls;
    private int listLabelsCalls;
    private int getLabelItemsCalls;

    @Override
    public TfvcItem getItem(String path, TfvcVersionDescriptor version, boolean includeContent) throws TfvcException {
      getItemCalls++;
      getItemPaths.add(path);
      getItemKeys.add(itemKey(path, version));
      getItemIncludeContent.add(Boolean.valueOf(includeContent));
      if (getItemException != null) {
        throw getItemException;
      }
      String versionedKey = itemKey(path, version);
      if (itemsByPath.containsKey(versionedKey)) {
        return itemsByPath.get(versionedKey);
      }
      return itemsByPath.get(path);
    }

    @Override
    public byte[] getItemContent(String path, TfvcVersionDescriptor version) throws TfvcException {
      getItemContentCalls++;
      getItemContentPaths.add(path);
      String versionedKey = itemKey(path, version);
      getItemContentKeys.add(versionedKey);
      byte[] bytes = contentByPath.get(versionedKey);
      if (bytes == null) {
        throw new TfvcException("missing content for " + path);
      }
      return bytes;
    }

	    @Override
	    public Page<TfvcItem> listItems(String scopePath, String recursionLevel, TfvcVersionDescriptor version, PageRequest page) throws TfvcException {
	      listItemsCalls++;
	      listItemScopes.add(scopePath);
	      if (!listItemsPages.isEmpty()) {
	        return listItemsPages.get(Math.min(listItemsCalls - 1, listItemsPages.size() - 1));
	      }
	      throw new TfvcUnsupportedOperationException("not used");
	    }

	    @Override
	    public List<TfvcItem> getItemsBatch(List<String> paths, TfvcVersionDescriptor version) throws TfvcException {
	      getItemsBatchCalls++;
	      getItemsBatchSizes.add(Integer.valueOf(paths.size()));
	      getItemsBatchPathBatches.add(new ArrayList<String>(paths));
	      if (getItemsBatchException != null) {
	        throw getItemsBatchException;
	      }
	      if (getItemsBatchRuntimeException != null) {
	        throw getItemsBatchRuntimeException;
	      }
	      List<TfvcItem> result = new ArrayList<TfvcItem>();
      for (String path : paths) {
        TfvcItem item = batchItemsByPath.get(path);
        if (item != null) {
          result.add(item);
        }
      }
      return result;
    }

    @Override
    public Page<TfvcChangesetRef> listChangesets(TfvcChangesetQuery query, PageRequest page) {
      listChangesetsCalls++;
      listChangesetQueries.add(query);
      listChangesetsTops.add(page.getTop());
      listChangesetsSkips.add(page.getSkip());
      int start = Math.min(page.getSkip(), changesetRefs.size());
      int end = Math.min(start + page.getTop(), changesetRefs.size());
      return new Page<TfvcChangesetRef>(new ArrayList<TfvcChangesetRef>(changesetRefs.subList(start, end)),
          page, end < changesetRefs.size());
    }

    @Override
    public TfvcChangeset getChangeset(int changesetId, int maxChangeCount, boolean includeWorkItems, boolean includeSourceRename) {
      getChangesetCalls++;
      TfvcChangesetRef ref = changesetMetadata.containsKey(changesetId)
          ? changesetMetadata.get(changesetId)
          : ref(changesetId);
      List<TfvcChange> changes = Collections.<TfvcChange>emptyList();
      boolean hasMore = false;
      if (maxChangeCount > 0 && changesByChangeset.containsKey(changesetId)) {
        List<TfvcChange> source = changesByChangeset.get(changesetId);
        int end = Math.min(maxChangeCount, source.size());
        changes = new ArrayList<TfvcChange>(source.subList(0, end));
        hasMore = source.size() > end;
      }
      return new TfvcChangeset(ref, changes, hasMore);
    }

    @Override
    public Page<TfvcChange> getChangesetChanges(int changesetId, PageRequest page) throws TfvcException {
      getChangesetChangesCalls++;
      if (getChangesetChangesException != null) {
        throw getChangesetChangesException;
      }
      List<TfvcChange> changes = changesByChangeset.containsKey(changesetId)
          ? changesByChangeset.get(changesetId)
          : Collections.<TfvcChange>emptyList();
      int start = Math.min(page.getSkip(), changes.size());
      int end = Math.min(start + page.getTop(), changes.size());
      return new Page<TfvcChange>(new ArrayList<TfvcChange>(changes.subList(start, end)), page, end < changes.size());
    }

    @Override
    public TfvcChangeset createChangeset(TfvcChangesetCreateRequest request) throws TfvcException {
      throw new TfvcUnsupportedOperationException("not used");
    }

    @Override
    public Page<TfvcShelveset> listShelvesets(String name, String owner, PageRequest page) throws TfvcException {
      throw new TfvcUnsupportedOperationException("not used");
    }

    @Override
    public Page<TfvcLabel> listLabels(String labelScope, String name, String owner, PageRequest page) throws TfvcException {
      listLabelsCalls++;
      listLabelScopes.add(labelScope);
      listLabelNames.add(name);
      listLabelOwners.add(owner);
      listLabelsTops.add(page.getTop());
      listLabelsSkips.add(page.getSkip());
      if (listLabelsException != null) {
        throw listLabelsException;
      }
      int start = Math.min(page.getSkip(), labels.size());
      int end = Math.min(start + page.getTop(), labels.size());
      return new Page<TfvcLabel>(new ArrayList<TfvcLabel>(labels.subList(start, end)), page, end < labels.size());
    }

    @Override
    public Page<TfvcItem> getLabelItems(String labelId, PageRequest page) throws TfvcException {
      getLabelItemsCalls++;
      getLabelItemIds.add(labelId);
      getLabelItemTops.add(page.getTop());
      getLabelItemSkips.add(page.getSkip());
      List<TfvcItem> items = labelItemsById.containsKey(labelId)
          ? labelItemsById.get(labelId)
          : Collections.<TfvcItem>emptyList();
      int start = Math.min(page.getSkip(), items.size());
      int end = Math.min(start + page.getTop(), items.size());
      return new Page<TfvcItem>(new ArrayList<TfvcItem>(items.subList(start, end)), page, end < items.size());
    }

    @Override
    public List<TfvcBranch> getBranches(String scopePath, boolean includeDeleted) throws TfvcException {
      throw new TfvcUnsupportedOperationException("not used");
    }

    @Override
    public TfvcShelveset getShelveset(String shelvesetId, boolean includeDetails, boolean includeWorkItems, int maxChangeCount) throws TfvcException {
      throw new TfvcUnsupportedOperationException("not used");
    }

    @Override
    public Page<TfvcChange> getShelvesetChanges(String shelvesetId, PageRequest page) throws TfvcException {
      throw new TfvcUnsupportedOperationException("not used");
    }

    @Override
    public List<TfvcWorkItem> getShelvesetWorkItems(String shelvesetId) throws TfvcException {
      throw new TfvcUnsupportedOperationException("not used");
    }

    @Override
    public TfvcCapabilities getCapabilities() {
      return TfvcCapabilities.restDefaults();
    }

    @Override
    public void close() {
    }
  }

  private static final class CountingWitClient implements WitClient {
    private final List<Integer> queryIds = new ArrayList<Integer>();
    private final Map<Integer, WitWorkItem> itemsById = new LinkedHashMap<Integer, WitWorkItem>();
    private final List<WitWorkItemRelation> relationRows = new ArrayList<WitWorkItemRelation>();
    private final List<String> wiqlQueries = new ArrayList<String>();
    private final List<Integer> batchSizes = new ArrayList<Integer>();
    private final List<List<String>> batchFields = new ArrayList<List<String>>();
    private final List<String> batchExpands = new ArrayList<String>();
    private final List<String> batchErrorPolicies = new ArrayList<String>();
    private WitException queryException;
    private WitException batchException;
    private String queryType = "flat";
    private int clientCalls;
    private int queryByWiqlCalls;
    private int getWorkItemsBatchCalls;

    @Override
    public WitQueryResult queryByWiql(String wiql, int top) throws WitException {
      queryByWiqlCalls++;
      wiqlQueries.add(wiql);
      if (queryException != null) {
        throw queryException;
      }
      if ("tree".equalsIgnoreCase(queryType) ||
          "oneHop".equalsIgnoreCase(queryType) ||
          "one-hop".equalsIgnoreCase(queryType)) {
        return relationResult(queryType, relationRows);
      }
      List<WitWorkItemReference> references = new ArrayList<WitWorkItemReference>();
      for (Integer id : queryIds) {
        references.add(new WitWorkItemReference(id.intValue(), "url/" + id));
      }
      return new WitQueryResult(queryType, references);
    }

    @Override
    public List<WitWorkItem> getWorkItemsBatch(List<Integer> ids, List<String> fields, String expand, String errorPolicy)
        throws WitException {
      getWorkItemsBatchCalls++;
      batchSizes.add(Integer.valueOf(ids.size()));
      batchFields.add(new ArrayList<String>(fields));
      batchExpands.add(expand);
      batchErrorPolicies.add(errorPolicy);
      if (batchException != null) {
        throw batchException;
      }
      List<WitWorkItem> result = new ArrayList<WitWorkItem>();
      for (Integer id : ids) {
        WitWorkItem item = itemsById.get(id);
        if (item != null) {
          result.add(item);
        }
      }
      return result;
    }

    @Override
    public WitSavedQuery getSavedQueryHierarchy(int depth) {
      return savedQuery("Root", "", WitSavedQueryKind.FOLDER);
    }

    @Override
    public WitSavedQuery getSavedQuery(String queryPathOrId, int depth) {
      return savedQuery(queryPathOrId == null ? "Root" : queryPathOrId, "", WitSavedQueryKind.FOLDER);
    }

    @Override
    public void linkChangeset(int workItemId, int changesetId) {
    }

    @Override
    public void close() {
    }
  }

  private static final class TestServerInfo extends ServerInfo {
    private final VersionControlServer vcs;

    private TestServerInfo(VersionControlServer vcs) {
      super(URI.create("https://dev.azure.com/example"), "test-guid", beans());
      this.vcs = vcs;
    }

    @Override
    public VersionControlServer getVCS() {
      return vcs;
    }
  }

  private static final class TestQueriesTreeContext implements QueriesTreeContext {
    private final ServerInfo server;

    private TestQueriesTreeContext(ServerInfo server) {
      this.server = server;
    }

    @Override
    public org.jetbrains.tfsIntegration.checkin.CheckinParameters getState() {
      return null;
    }

    @Override
    public ServerInfo getServer() {
      return server;
    }

    public WitSavedQuery getSavedQueryHierarchy(String projectName) {
      return savedQuery("Root", "", WitSavedQueryKind.FOLDER);
    }

    public WitSavedQuery getSavedQuery(String projectName, String queryPathOrId) {
      return savedQuery(queryPathOrId == null ? "Root" : queryPathOrId, "", WitSavedQueryKind.FOLDER);
    }

    @Override
    public void queryWorkItems(TfsExecutionUtil.Process<WorkItemsQueryResult> query) {
    }
  }
}
