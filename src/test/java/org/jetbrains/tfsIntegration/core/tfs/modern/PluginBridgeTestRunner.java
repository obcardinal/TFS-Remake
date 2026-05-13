package org.jetbrains.tfsIntegration.core.tfs.modern;

import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Change;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ChangeType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ChangeType_type0;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ExtendedItem;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Item;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.VersionControlLabel;
import com.microsoft.schemas.teamfoundation._2005._06.workitemtracking.clientservices._03.Expression_type0;
import com.microsoft.schemas.teamfoundation._2005._06.workitemtracking.clientservices._03.GroupOperatorType;
import com.microsoft.schemas.teamfoundation._2005._06.workitemtracking.clientservices._03.GroupType;
import com.microsoft.schemas.teamfoundation._2005._06.workitemtracking.clientservices._03.OperatorType;
import com.microsoft.schemas.teamfoundation._2005._06.workitemtracking.clientservices._03.Query_type0E;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URI;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.jetbrains.tfsIntegration.core.configuration.Credentials;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItem;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItemField;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItemState;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItemType;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItemsQuery;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.tfvc.RestTfvcClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcChange;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetRef;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcClientConfig;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;
import org.jetbrains.tfsIntegration.tfvc.TfvcHttpException;
import org.jetbrains.tfsIntegration.tfvc.TfvcIdentity;
import org.jetbrains.tfsIntegration.tfvc.TfvcItem;
import org.jetbrains.tfsIntegration.tfvc.TfvcLabel;
import org.jetbrains.tfsIntegration.wit.RestWitClient;
import org.jetbrains.tfsIntegration.wit.WitClient;
import org.jetbrains.tfsIntegration.wit.WitHttpException;
import org.jetbrains.tfsIntegration.wit.WitWorkItem;

public final class PluginBridgeTestRunner {
  private static final URI FACTORY_TEST_URI = URI.create("https://dev.azure.example.invalid/tfs/DefaultCollection");

  public static void main(String[] args) throws Exception {
    testRestDownloadKeyRoundTrip();
    testItemMappingCreatesDownloadMarker();
    testAddChangeMappingMatchesLegacyExpectations();
    testUndeleteDoesNotBecomeDelete();
    testChangesetMappingSetsIdentityAndDate();
    testLabelMappingCreatesLegacyVersionControlLabel();
    testExtendedItemMappingCreatesStatusSafeDefaults();
    testExtendedItemMergePreservesLocalAndPendingState();
    testWorkspaceAnnotationVersionResolvesCleanLocalVersion();
    testWorkspaceAnnotationVersionRejectsUnsafeStates();
    testWorkspaceAnnotationVersionPreservesSpecialPaths();
    testWorkItemMappingPreservesOldDtoShape();
    testWorkItemQueryMapsKnownSoapQueryToWiql();
    testWorkItemQueryMapsCurrentUserMacroUnquoted();
    testWorkItemQueryMapsPredefinedLegacyShapes();
    testWorkItemQueryReportsUnsupportedShapes();
    testWorkItemMappingHandlesMissingOptionalAndStringIdentity();
    testTfvcFactoryNoAuthDecisionDoesNotRemainStuckAfterPatAppears();
    testTfvcFactoryRestDisabledDecisionDoesNotRemainStuckAfterEnabled();
    testTfvcFactoryTokenRotationRebuildsAuthProviderWithoutExposingToken();
    testTfvcFactoryPatPriorityOverBearerIsDeterministic();
    testTfvcFactoryAlternateCredentialsRefreshesWithoutPasswordLeak();
    testTfvcFactoryEntraCredentialsEnableRestWithoutTokenLeak();
    testTfvcFactoryEntraAccountSwitchRebuildsClientWithoutTokenLeak();
    testTfvcFactoryOpaqueEntraAccountSwitchRebuildsClientWithoutTokenLeak();
    testTfvcFactoryOldEntraClientStopsAfterAccountChange();
	    testTfvcFactoryOldEntraClientStopsAfterCredentialRemoval();
	    testTfvcFactoryOpaqueOldEntraClientStopsAfterAccountChange();
	    testTfvcFactoryEntraCredentialsBlockLegacyFallbackWithoutTokenLeak();
	    testRefreshingEntraProviderIdentityDoesNotRetainTokenSet();
	    testTfvcFactoryAccessTokenOnlyNearExpiryStillAppliesUntilExpiry();
    testTfvcFactoryPatPriorityOverEntraIsDeterministic();
    testWitFactoryNoAuthDecisionDoesNotRemainStuckAfterPatAppears();
    testWitFactoryTokenRotationRebuildsAuthProviderWithoutExposingToken();
    testWitFactoryEntraCredentialsEnableRestWithoutTokenLeak();
    testWitFactoryEntraAccountSwitchRebuildsClientWithoutTokenLeak();
    testWitFactoryOpaqueEntraAccountSwitchRebuildsClientWithoutTokenLeak();
    testWitFactoryOldEntraClientStopsAfterAccountChange();
    testWitFactoryOldEntraClientStopsAfterCredentialRemoval();
    testWitFactoryOpaqueOldEntraClientStopsAfterAccountChange();
    testWitFactoryEntraCredentialsBlockLegacyFallbackWithoutTokenLeak();
    testEntraOAuthDefaultScopeUsesAzureDevOpsResourceId();
    testEntraOAuthDefaultScopeDocumentationMatchesSource();
    testVerifierGuardsEntraDefaultScope();
    testEntraOAuthTenantValidationRejectsMalformedTenant();
    testEntraOAuthStableOpaqueAccountAcceptsRotatedRefresh();
    testEntraOAuthOpaqueTokensDoNotShareGenericAccountCacheKey();
    testEntraOAuthRefreshLockUsesNormalizedServerUriWhenAccessible();
    testEntraOAuthTokenResponseRequiresAccessTokenAndPreservesRefreshFallback();
    testExceptionMappersRedactSecretUris();
    testInstalledVerifierGuardsClassListAndMissingTarget();
    System.out.println("All TFVC plugin bridge tests passed");
  }

  private static void testRestDownloadKeyRoundTrip() {
    String path = "$/Проект/Folder With Space/File #1 + %.cs";
    String key = RestDownloadKey.create(path, 307899);
    RestDownloadKey parsed = RestDownloadKey.parse(key);
    assertEquals(path, parsed.getPath(), "download key path");
    assertEquals(307899, parsed.getChangeset(), "download key changeset");
  }

  private static void testItemMappingCreatesDownloadMarker() {
    TfvcItem tfvcItem = new TfvcItem(42, 123, "$/Project/File.cs", false, 10L, null, 1200, null, null);
    Item item = SoapTfvcMapper.toSoapItem(tfvcItem, true);
    assertEquals(42, item.getItemid(), "item id");
    assertEquals(123, item.getCs(), "changeset");
    assertEquals(ItemType.File, item.getType(), "item type");
    assertEquals(1200, item.getEnc(), "item encoding");
    assertTrue(RestDownloadKey.isRestDownloadKey(item.getDurl()), "download marker should be modern REST marker");
  }

  private static void testAddChangeMappingMatchesLegacyExpectations() {
    TfvcItem tfvcItem = new TfvcItem(42, 123, "$/Project/File.cs", false, 10L, null, null, null);
    Change change = SoapTfvcMapper.toSoapChange(new TfvcChange(tfvcItem, "add", null), false);
    assertContains(change, ChangeType_type0.Add);
    assertContains(change, ChangeType_type0.Encoding);
    assertContains(change, ChangeType_type0.Edit);
  }

  private static void testUndeleteDoesNotBecomeDelete() {
    TfvcItem tfvcItem = new TfvcItem(42, 123, "$/Project/File.cs", false, 10L, null, null, null);
    Change change = SoapTfvcMapper.toSoapChange(new TfvcChange(tfvcItem, "undelete", null), false);
    assertContains(change, ChangeType_type0.Undelete);
    assertNotContains(change, ChangeType_type0.Delete);
  }

  private static void testChangesetMappingSetsIdentityAndDate() {
    TfvcIdentity author = new TfvcIdentity("id", "Display Name", "domain\\user");
    TfvcChangesetRef ref = new TfvcChangesetRef(307899, "comment", Instant.parse("2024-01-02T03:04:05Z"), author, author, null);
    com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Changeset changeset =
        SoapTfvcMapper.toSoapChangeset(ref, Collections.<TfvcChange>emptyList(), false);
    assertEquals(307899, changeset.getCset(), "changeset id");
    assertEquals("domain\\user", changeset.getOwner(), "owner");
    assertEquals("Display Name", changeset.getOwnerdisp(), "owner display");
    assertEquals(2024, changeset.getDate().get(java.util.Calendar.YEAR), "year");
  }

  private static void testLabelMappingCreatesLegacyVersionControlLabel() {
    TfvcIdentity owner = new TfvcIdentity("owner-id", "Owner Display", "DOMAIN\\owner");
    TfvcLabel label = new TfvcLabel("2882", "Release #1", "Label description", "$/Project Folder",
        owner, Instant.parse("2024-01-02T03:04:05Z"), "url");
    List<TfvcItem> items = new ArrayList<TfvcItem>();
    items.add(new TfvcItem(10, 12, "$/Project Folder/File #1.cs", false, 100L, null, 65001, null, null));
    items.add(new TfvcItem(11, 12, "$/Проект/Папка", true, null, null, null, null, null));

    VersionControlLabel mapped = SoapTfvcMapper.toSoapLabel(label, items, true);

    assertEquals("Release #1", mapped.getName(), "label name");
    assertEquals("$/Project Folder", mapped.getScope(), "label scope");
    assertEquals("DOMAIN\\owner", mapped.getOwner(), "label owner");
    assertEquals("Owner Display", mapped.getOwnerdisp(), "label owner display");
    assertEquals(2882, mapped.getLid(), "label id");
    assertEquals("Label description", mapped.getComment(), "label comment");
    assertEquals(2, mapped.getItems().getItem().length, "label items count");
    assertEquals("$/Project Folder/File #1.cs", mapped.getItems().getItem()[0].getItem(), "label item path");
    assertTrue(RestDownloadKey.isRestDownloadKey(mapped.getItems().getItem()[0].getDurl()), "label item download marker");
    assertEquals(ItemType.Folder, mapped.getItems().getItem()[1].getType(), "label folder item type");
  }

  private static void testExtendedItemMappingCreatesStatusSafeDefaults() {
    TfvcItem tfvcItem = new TfvcItem(77, 307899, "$/Проект/Folder With Space/File #1 + %.cs",
        false, 25L, "hash", 65001, null, null);
    ExtendedItem item = ExtendedItemMetadataMapper.toExtendedItem(tfvcItem, "C:/workspace/File #1 + %.cs", 307898);
    assertEquals(77, item.getItemid(), "extended item id");
    assertEquals(307899, item.getLatest(), "extended latest");
    assertEquals(307898, item.getLver(), "extended local version");
    assertEquals("$/Проект/Folder With Space/File #1 + %.cs", item.getSitem(), "extended source path");
    assertEquals("$/Проект/Folder With Space/File #1 + %.cs", item.getTitem(), "extended target path");
    assertEquals("C:/workspace/File #1 + %.cs", item.getLocal(), "extended local path");
    assertEquals(ItemType.File, item.getType(), "extended item type");
    assertEquals(65001, item.getEnc(), "extended encoding");
    assertNotContains(item.getChg(), ChangeType_type0.Edit);
  }

  private static void testExtendedItemMergePreservesLocalAndPendingState() {
    ExtendedItem legacy = new ExtendedItem();
    legacy.setItemid(11);
    legacy.setLatest(100);
    legacy.setLver(99);
    legacy.setLocal("C:/workspace/Old.cs");
    legacy.setSitem("$/Project/Old.cs");
    legacy.setTitem("$/Project/New.cs");
    legacy.setType(ItemType.File);
    ChangeType pending = new ChangeType();
    pending.setChangeType_type0(new ChangeType_type0[] { ChangeType_type0.Rename, ChangeType_type0.Edit });
    legacy.setChg(pending);

    TfvcItem rest = new TfvcItem(11, 101, "$/Project/New.cs", false, 10L, null, null, null, null);
    ExtendedItem merged = ExtendedItemMetadataMapper.mergeServerMetadata(legacy, rest);
    assertEquals(99, merged.getLver(), "merge preserves local version");
    assertEquals("C:/workspace/Old.cs", merged.getLocal(), "merge preserves local path");
    assertEquals("$/Project/Old.cs", merged.getSitem(), "merge preserves source path");
    assertEquals("$/Project/New.cs", merged.getTitem(), "merge preserves target path");
    assertEquals(101, merged.getLatest(), "merge updates latest");
    assertTrue(ExtendedItemMetadataMapper.hasLocalPendingState(merged), "merge preserves pending state");
  }

  private static void testWorkspaceAnnotationVersionResolvesCleanLocalVersion() {
    ExtendedItem stale = cleanFile("$/Project/File.cs", 42, 50);
    WorkspaceAnnotationVersionResolver.Decision staleDecision =
        WorkspaceAnnotationVersionResolver.resolveCurrentFile(stale, "C:/workspace/File.cs");
    assertTrue(staleDecision.isResolved(), "stale clean file should resolve");
    assertEquals(42, staleDecision.getChangesetVersion(), "stale clean file should use local version, not latest");
    assertEquals("$/Project/File.cs", staleDecision.getServerPath(), "stale clean file server path");

    ExtendedItem current = cleanFile("$/Project/File.cs", 50, 50);
    WorkspaceAnnotationVersionResolver.Decision currentDecision =
        WorkspaceAnnotationVersionResolver.resolveCurrentFile(current, "C:/workspace/File.cs");
    assertTrue(currentDecision.isResolved(), "current clean file should resolve");
    assertEquals(50, currentDecision.getChangesetVersion(), "current clean file version");
  }

  private static void testWorkspaceAnnotationVersionRejectsUnsafeStates() {
    assertNotResolved(cleanFile("$/Project/File.cs", 0, 50), "lver zero");
    assertNotResolved(cleanFile("$/Project/File.cs", ExtendedItemMetadataMapper.UNKNOWN_INT, 50), "missing lver");

    ExtendedItem folder = cleanFile("$/Project/Folder", 42, 50);
    folder.setType(ItemType.Folder);
    assertNotResolved(folder, "folder");

    ExtendedItem deleted = cleanFile("$/Project/File.cs", 42, 50);
    deleted.setDid(12);
    assertNotResolved(deleted, "deleted");

    assertNotResolved(cleanFile("$/Project/File.cs", 42, 50), null, "unmapped local path");
    assertNotResolved(cleanFile(null, 42, 50), "missing server path");

    ChangeType_type0[] unsafe = new ChangeType_type0[] {
        ChangeType_type0.Edit,
        ChangeType_type0.Add,
        ChangeType_type0.Delete,
        ChangeType_type0.Rename,
        ChangeType_type0.Merge,
        ChangeType_type0.Branch,
        ChangeType_type0.Rollback,
        ChangeType_type0.Undelete,
        ChangeType_type0.SourceRename,
        ChangeType_type0.Property,
        ChangeType_type0.Encoding
    };
    for (int i = 0; i < unsafe.length; i++) {
      ExtendedItem item = cleanFile("$/Project/File.cs", 42, 50);
      item.setChg(change(unsafe[i]));
      assertNotResolved(item, "pending " + unsafe[i].getValue());
    }

    ExtendedItem extendedChange = cleanFile("$/Project/File.cs", 42, 50);
    extendedChange.setChgEx(1);
    assertNotResolved(extendedChange, "extended pending state");

    ExtendedItem otherChange = cleanFile("$/Project/File.cs", 42, 50);
    otherChange.setOchg(true);
    assertNotResolved(otherChange, "other pending state");
  }

  private static void testWorkspaceAnnotationVersionPreservesSpecialPaths() {
    String[] paths = new String[] {
        "$/Project/File.cs",
        "$/Project Folder/File #1.cs",
        "$/Project/Percent%File.cs",
        "$/Project/Plus+File.cs",
        "$/Проект/Файл.cs"
    };
    for (int i = 0; i < paths.length; i++) {
      WorkspaceAnnotationVersionResolver.Decision decision =
          WorkspaceAnnotationVersionResolver.resolveCurrentFile(cleanFile(paths[i], 7, 9),
              "C:/workspace/File" + i + ".cs");
      assertTrue(decision.isResolved(), "special path should resolve: " + paths[i]);
      assertEquals(paths[i], decision.getServerPath(), "special path should be preserved");
      assertEquals(7, decision.getChangesetVersion(), "special path local version");
    }
  }

  private static void testWorkItemMappingPreservesOldDtoShape() {
    Map<String, Object> fields = new LinkedHashMap<String, Object>();
    fields.put(WorkItemField.ID.getSerialized(), Integer.valueOf(101));
    fields.put(WorkItemField.STATE.getSerialized(), "Active");
    fields.put(WorkItemField.TITLE.getSerialized(), "Fix unicode Файл");
    fields.put(WorkItemField.REVISION.getSerialized(), Integer.valueOf(7));
    fields.put(WorkItemField.TYPE.getSerialized(), "Bug");
    fields.put(WorkItemField.REASON.getSerialized(), "New");
    Map<String, Object> identity = new LinkedHashMap<String, Object>();
    identity.put("displayName", "Owner Display");
    identity.put("uniqueName", "DOMAIN\\owner");
    fields.put(WorkItemField.ASSIGNED_TO.getSerialized(), identity);

    WorkItem mapped = WitWorkItemMapper.toLegacy(new WitWorkItem(101, 3, fields, "url"));

    assertEquals(101, mapped.getId(), "work item id");
    assertEquals("Owner Display", mapped.getAssignedTo(), "work item assigned to display");
    assertEquals(WorkItemState.ACTIVE, mapped.getState(), "work item state");
    assertEquals("Fix unicode Файл", mapped.getTitle(), "work item title");
    assertEquals(7, mapped.getRevision(), "work item revision field");
    assertEquals(WorkItemType.BUG, mapped.getType(), "work item type");
    assertEquals("New", mapped.getReason(), "work item reason");
  }

  private static void testWorkItemQueryMapsKnownSoapQueryToWiql() {
    Expression_type0 assigned = new Expression_type0();
    assigned.setColumn(WorkItemField.ASSIGNED_TO.getSerialized());
    assigned.setOperator(OperatorType.equals);
    assigned.setString("O'Connor");

    Expression_type0 state = new Expression_type0();
    state.setColumn(WorkItemField.STATE.getSerialized());
    state.setOperator(OperatorType.equals);
    state.setString(WorkItemState.ACTIVE.getName());

    GroupType group = new GroupType();
    group.setGroupOperator(GroupOperatorType.And);
    group.setExpression(new Expression_type0[] { assigned, state });

    Query_type0E query = new Query_type0E();
    query.setGroup(group);

    String wiql = WorkItemQueryWiqlMapper.toWiql(query);
    assertEquals("SELECT [System.Id] FROM WorkItems WHERE [System.AssignedTo] = 'O''Connor' AND [System.State] = 'Active' ORDER BY [System.Id]",
        wiql, "mapped WIQL");
  }

  private static void testWorkItemQueryMapsPredefinedLegacyShapes() {
    Query_type0E all = new Query_type0E();
    Expression_type0 id = new Expression_type0();
    id.setColumn(WorkItemField.ID.getSerialized());
    id.setOperator(OperatorType.equalsGreater);
    id.setNumber(0);
    all.setExpression(id);
    WorkItemQueryWiqlMapper.Decision allDecision = WorkItemQueryWiqlMapper.map(all);
    assertTrue(allDecision.isSupported(), "All query should be supported");
    assertEquals("SELECT [System.Id] FROM WorkItems WHERE [System.Id] >= 0 ORDER BY [System.Id]",
        allDecision.getWiql(), "All query WIQL");

    Query_type0E assigned = new Query_type0E();
    assigned.setExpression(textExpression(WorkItemField.ASSIGNED_TO, OperatorType.equals, "DOMAIN\\owner Файл"));
    WorkItemQueryWiqlMapper.Decision assignedDecision = WorkItemQueryWiqlMapper.map(assigned);
    assertTrue(assignedDecision.isSupported(), "AllMy query should be supported");
    assertEquals("SELECT [System.Id] FROM WorkItems WHERE [System.AssignedTo] = 'DOMAIN\\owner Файл' ORDER BY [System.Id]",
        assignedDecision.getWiql(), "AllMy query WIQL");
  }

  private static void testWorkItemQueryMapsCurrentUserMacroUnquoted() {
    Query_type0E allMy = new Query_type0E();
    allMy.setExpression(textExpression(WorkItemField.ASSIGNED_TO, OperatorType.equals,
        WorkItemsQuery.CURRENT_USER_MACRO));
    WorkItemQueryWiqlMapper.Decision allMyDecision = WorkItemQueryWiqlMapper.map(allMy);
    assertTrue(allMyDecision.isSupported(), "current-user assigned query should be supported");
    assertEquals("SELECT [System.Id] FROM WorkItems WHERE [System.AssignedTo] = @Me ORDER BY [System.Id]",
        allMyDecision.getWiql(), "current-user macro must not be quoted");

    GroupType allMyActiveGroup = new GroupType();
    allMyActiveGroup.setGroupOperator(GroupOperatorType.And);
    allMyActiveGroup.setExpression(new Expression_type0[] {
        textExpression(WorkItemField.ASSIGNED_TO, OperatorType.equals, WorkItemsQuery.CURRENT_USER_MACRO),
        textExpression(WorkItemField.STATE, OperatorType.equals, WorkItemState.ACTIVE.getName())
    });
    Query_type0E allMyActive = new Query_type0E();
    allMyActive.setGroup(allMyActiveGroup);
    WorkItemQueryWiqlMapper.Decision allMyActiveDecision = WorkItemQueryWiqlMapper.map(allMyActive);
    assertTrue(allMyActiveDecision.isSupported(), "current-user active query should be supported");
    assertEquals("SELECT [System.Id] FROM WorkItems WHERE [System.AssignedTo] = @Me AND [System.State] = 'Active' ORDER BY [System.Id]",
        allMyActiveDecision.getWiql(), "current-user active WIQL");
  }

  private static void testWorkItemQueryReportsUnsupportedShapes() {
    Expression_type0 unsupportedField = textExpression("System.AreaPath", OperatorType.under, "$/Project");
    Query_type0E unsupportedQuery = new Query_type0E();
    unsupportedQuery.setExpression(unsupportedField);
    WorkItemQueryWiqlMapper.Decision unsupported = WorkItemQueryWiqlMapper.map(unsupportedQuery);
    assertTrue(!unsupported.isSupported(), "unsupported field/operator should not map to WIQL");
    assertTrue(unsupported.getReason().contains("unsupported field"), "unsupported field reason");

    Query_type0E ambiguous = new Query_type0E();
    ambiguous.setExpression(textExpression(WorkItemField.STATE, OperatorType.equals, "Active"));
    GroupType group = new GroupType();
    group.setGroupOperator(GroupOperatorType.And);
    group.setExpression(new Expression_type0[] { textExpression(WorkItemField.TYPE, OperatorType.equals, "Bug") });
    ambiguous.setGroup(group);
    WorkItemQueryWiqlMapper.Decision ambiguousDecision = WorkItemQueryWiqlMapper.map(ambiguous);
    assertTrue(!ambiguousDecision.isSupported(), "ambiguous query should not map to broad WIQL");
    assertTrue(ambiguousDecision.getReason().contains("exactly one"), "ambiguous query reason");

    GroupType or = new GroupType();
    or.setGroupOperator(GroupOperatorType.Or);
    or.setExpression(new Expression_type0[] {
        textExpression(WorkItemField.STATE, OperatorType.equals, "Active"),
        textExpression(WorkItemField.STATE, OperatorType.equals, "Resolved")
    });
    Query_type0E orQuery = new Query_type0E();
    orQuery.setGroup(or);
    WorkItemQueryWiqlMapper.Decision orDecision = WorkItemQueryWiqlMapper.map(orQuery);
    assertTrue(!orDecision.isSupported(), "OR query should remain unsupported unless old runtime shape proves it");
    assertTrue(orDecision.getReason().contains("group operator"), "OR unsupported reason");

    Query_type0E containsQuery = new Query_type0E();
    containsQuery.setExpression(textExpression(WorkItemField.TITLE, OperatorType.contains, "Файл O'Connor"));
    WorkItemQueryWiqlMapper.Decision containsDecision = WorkItemQueryWiqlMapper.map(containsQuery);
    assertTrue(!containsDecision.isSupported(), "contains title query should not map to broad WIQL");
    assertTrue(containsDecision.getReason().contains("unsupported field"), "contains unsupported reason");
  }

  private static void testWorkItemMappingHandlesMissingOptionalAndStringIdentity() {
    Map<String, Object> fields = new LinkedHashMap<String, Object>();
    fields.put(WorkItemField.ID.getSerialized(), Integer.valueOf(102));
    fields.put(WorkItemField.STATE.getSerialized(), "Closed");
    fields.put(WorkItemField.TITLE.getSerialized(), "Non ASCII Łódź");
    fields.put(WorkItemField.TYPE.getSerialized(), "Task");
    fields.put(WorkItemField.ASSIGNED_TO.getSerialized(), "DOMAIN\\owner");

    WorkItem mapped = WitWorkItemMapper.toLegacy(new WitWorkItem(102, 9, fields, "url"));

    assertEquals(102, mapped.getId(), "minimal work item id");
    assertEquals("DOMAIN\\owner", mapped.getAssignedTo(), "string identity fallback");
    assertEquals(WorkItemState.CLOSED, mapped.getState(), "minimal work item state");
    assertEquals("Non ASCII Łódź", mapped.getTitle(), "minimal work item title");
    assertEquals(9, mapped.getRevision(), "missing revision field falls back to rev");
    assertEquals(WorkItemType.TASK, mapped.getType(), "minimal work item type");
    assertEquals("", mapped.getReason(), "missing reason becomes empty string");
  }

  private static void testTfvcFactoryNoAuthDecisionDoesNotRemainStuckAfterPatAppears() throws Exception {
    withRestPropertiesCleared(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        PluginTfvcClientFactory factory = new PluginTfvcClientFactory(FACTORY_TEST_URI, serverUri -> null);
        assertEquals(null, factory.clientForPath("$/Project/File.cs"), "auto REST without auth");

        System.setProperty(PluginRestClientSettings.PROP_PAT, "PAT_TEST_VALUE_1");
        TfvcClient client = factory.clientForPath("$/Project/File.cs");
        assertTrue(client != null, "TFVC REST client should become available after PAT appears");
        assertEquals(patHeader("PAT_TEST_VALUE_1"), authorizationHeader(client), "TFVC refreshed PAT auth header");
      }
    });
  }

  private static void testTfvcFactoryRestDisabledDecisionDoesNotRemainStuckAfterEnabled() throws Exception {
    withRestPropertiesCleared(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        System.setProperty(PluginRestClientSettings.PROP_PAT, "PAT_TEST_VALUE_1");
        System.setProperty(PluginRestClientSettings.PROP_ENABLED, "false");
        PluginTfvcClientFactory factory = new PluginTfvcClientFactory(FACTORY_TEST_URI, serverUri -> null);
        assertEquals(null, factory.clientForPath("$/Project/File.cs"), "explicit REST disabled");

        System.setProperty(PluginRestClientSettings.PROP_ENABLED, "true");
        TfvcClient client = factory.clientForPath("$/Project/File.cs");
        assertTrue(client != null, "TFVC REST client should become available after REST is enabled");
        assertEquals(patHeader("PAT_TEST_VALUE_1"), authorizationHeader(client), "TFVC enabled PAT auth header");
      }
    });
  }

  private static void testTfvcFactoryTokenRotationRebuildsAuthProviderWithoutExposingToken() throws Exception {
    withRestPropertiesCleared(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        PluginTfvcClientFactory factory = new PluginTfvcClientFactory(FACTORY_TEST_URI, serverUri -> null);
        System.setProperty(PluginRestClientSettings.PROP_PAT, "PAT_TEST_VALUE_1");
        TfvcClient first = factory.clientForPath("$/Project/File.cs");
        assertEquals(patHeader("PAT_TEST_VALUE_1"), authorizationHeader(first), "TFVC initial PAT auth header");

        System.setProperty(PluginRestClientSettings.PROP_PAT, "PAT_TEST_VALUE_2");
        TfvcClient second = factory.clientForPath("$/Project/File.cs");
        assertTrue(second != first, "TFVC token rotation should create a new client");
        assertEquals(patHeader("PAT_TEST_VALUE_2"), authorizationHeader(second), "TFVC rotated PAT auth header");

        String cacheKeys = cacheKeys(factory);
        assertNotContains(cacheKeys, "PAT_TEST_VALUE_1", "TFVC cache key should not contain old PAT");
        assertNotContains(cacheKeys, "PAT_TEST_VALUE_2", "TFVC cache key should not contain new PAT");
      }
    });
  }

  private static void testTfvcFactoryPatPriorityOverBearerIsDeterministic() throws Exception {
    withRestPropertiesCleared(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        PluginTfvcClientFactory factory = new PluginTfvcClientFactory(FACTORY_TEST_URI, serverUri -> null);
        System.setProperty(PluginRestClientSettings.PROP_PAT, "PAT_TEST_VALUE_1");
        System.setProperty(PluginRestClientSettings.PROP_BEARER, "BEARER_TEST_VALUE_1");
        TfvcClient patClient = factory.clientForPath("$/Project/File.cs");
        assertEquals(patHeader("PAT_TEST_VALUE_1"), authorizationHeader(patClient), "PAT should win over bearer");

        System.clearProperty(PluginRestClientSettings.PROP_PAT);
        TfvcClient bearerClient = factory.clientForPath("$/Project/File.cs");
        assertEquals("Bearer BEARER_TEST_VALUE_1", authorizationHeader(bearerClient), "bearer should be used when PAT is absent");
      }
    });
  }

  private static void testTfvcFactoryAlternateCredentialsRefreshesWithoutPasswordLeak() throws Exception {
    withRestPropertiesCleared(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        AtomicReference<Credentials> credentials = new AtomicReference<Credentials>();
        PluginTfvcClientFactory factory = new PluginTfvcClientFactory(FACTORY_TEST_URI, serverUri -> credentials.get());
        assertEquals(null, factory.clientForPath("$/Project/File.cs"), "auto REST without stored credentials");

        credentials.set(new Credentials("DOMAIN\\user", "PASSWORD_TEST_VALUE_1", true, Credentials.Type.Alternate));
        TfvcClient client = factory.clientForPath("$/Project/File.cs");
        assertTrue(client != null, "alternate credentials should enable TFVC REST");
        assertEquals(basicHeader("DOMAIN\\user", "PASSWORD_TEST_VALUE_1"), authorizationHeader(client),
            "alternate credentials auth header");
        assertNotContains(cacheKeys(factory), "PASSWORD_TEST_VALUE_1", "TFVC cache key should not contain password");
      }
    });
  }

  private static void testTfvcFactoryEntraCredentialsEnableRestWithoutTokenLeak() throws Exception {
    withRestPropertiesCleared(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        String accessToken = "ENTRA_ACCESS_TOKEN_TEST_VALUE";
        String refreshToken = "ENTRA_REFRESH_TOKEN_TEST_VALUE";
        AtomicReference<Credentials> credentials = new AtomicReference<Credentials>(
            entraCredentials(accessToken, refreshToken));
        PluginTfvcClientFactory factory = new PluginTfvcClientFactory(FACTORY_TEST_URI, serverUri -> credentials.get());

        TfvcClient client = factory.clientForPath("$/Project/File.cs");
        assertTrue(client != null, "Entra credentials should enable TFVC REST");
        assertEquals("Bearer " + accessToken, authorizationHeader(client), "Entra credentials auth header");
        assertNotContains(cacheKeys(factory), accessToken, "TFVC cache key should not contain Entra access token");
        assertNotContains(cacheKeys(factory), refreshToken, "TFVC cache key should not contain Entra refresh token");
      }
    });
  }

  private static void testTfvcFactoryEntraAccountSwitchRebuildsClientWithoutTokenLeak() throws Exception {
    withRestPropertiesCleared(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        AtomicReference<Credentials> credentials = new AtomicReference<Credentials>(
            entraCredentials("ENTRA_ACCESS_TOKEN_ACCOUNT_A", "ENTRA_REFRESH_TOKEN_ACCOUNT_A", "account-a@example.invalid"));
        PluginTfvcClientFactory factory = new PluginTfvcClientFactory(FACTORY_TEST_URI, serverUri -> credentials.get());

        TfvcClient first = factory.clientForPath("$/Project/File.cs");
        assertEquals("Bearer ENTRA_ACCESS_TOKEN_ACCOUNT_A", authorizationHeader(first), "TFVC account A auth header");

        credentials.set(entraCredentials(
            "ENTRA_ACCESS_TOKEN_ACCOUNT_B",
            "ENTRA_REFRESH_TOKEN_ACCOUNT_B",
            "account-b@example.invalid"));
        TfvcClient second = factory.clientForPath("$/Project/File.cs");
        assertTrue(second != first, "TFVC Entra account switch should create a new client");
        assertEquals("Bearer ENTRA_ACCESS_TOKEN_ACCOUNT_B", authorizationHeader(second), "TFVC account B auth header");
        String cacheKeys = cacheKeys(factory);
        assertNotContains(cacheKeys, "ENTRA_ACCESS_TOKEN_ACCOUNT_A", "TFVC cache key should not contain account A access token");
        assertNotContains(cacheKeys, "ENTRA_ACCESS_TOKEN_ACCOUNT_B", "TFVC cache key should not contain account B access token");
        assertNotContains(cacheKeys, "account-a@example.invalid", "TFVC cache key should not expose account A");
        assertNotContains(cacheKeys, "account-b@example.invalid", "TFVC cache key should not expose account B");
      }
    });
  }

  private static void testTfvcFactoryOldEntraClientStopsAfterAccountChange() throws Exception {
    withRestPropertiesCleared(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        AtomicReference<Credentials> credentials = new AtomicReference<Credentials>(
            entraCredentials("ENTRA_ACCESS_TOKEN_OLD_ACCOUNT", "ENTRA_REFRESH_TOKEN_OLD_ACCOUNT", "old@example.invalid"));
        PluginTfvcClientFactory factory = new PluginTfvcClientFactory(FACTORY_TEST_URI, serverUri -> credentials.get());

        TfvcClient oldClient = factory.clientForPath("$/Project/File.cs");
        credentials.set(entraCredentials(
            "ENTRA_ACCESS_TOKEN_NEW_ACCOUNT",
            "ENTRA_REFRESH_TOKEN_NEW_ACCOUNT",
            "new@example.invalid"));

        assertAuthorizationUnavailable(oldClient,
            "existing TFVC Entra client must stop after switched account credentials");
      }
    });
  }

  private static void testTfvcFactoryOldEntraClientStopsAfterCredentialRemoval() throws Exception {
    withRestPropertiesCleared(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        AtomicReference<Credentials> credentials = new AtomicReference<Credentials>(
            entraCredentials("ENTRA_ACCESS_TOKEN_REMOVED_ACCOUNT", "ENTRA_REFRESH_TOKEN_REMOVED_ACCOUNT",
                "removed@example.invalid"));
        PluginTfvcClientFactory factory = new PluginTfvcClientFactory(FACTORY_TEST_URI, serverUri -> credentials.get());

        TfvcClient oldClient = factory.clientForPath("$/Project/File.cs");
        assertEquals("Bearer ENTRA_ACCESS_TOKEN_REMOVED_ACCOUNT", authorizationHeader(oldClient),
            "TFVC initial removable account auth header");
        credentials.set(null);

        assertAuthorizationUnavailable(oldClient,
            "existing TFVC Entra client must stop after stored credentials are removed");
      }
    });
  }

  private static void testTfvcFactoryOpaqueEntraAccountSwitchRebuildsClientWithoutTokenLeak() throws Exception {
    withRestPropertiesCleared(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        AtomicReference<Credentials> credentials = new AtomicReference<Credentials>(
            entraCredentials("ENTRA_OPAQUE_ACCESS_A", "ENTRA_OPAQUE_REFRESH_A", null));
        PluginTfvcClientFactory factory = new PluginTfvcClientFactory(FACTORY_TEST_URI, serverUri -> credentials.get());

        TfvcClient first = factory.clientForPath("$/Project/File.cs");
        assertEquals("Bearer ENTRA_OPAQUE_ACCESS_A", authorizationHeader(first), "TFVC opaque account A auth header");

        credentials.set(entraCredentials("ENTRA_OPAQUE_ACCESS_B", "ENTRA_OPAQUE_REFRESH_B", null));
        TfvcClient second = factory.clientForPath("$/Project/File.cs");
        assertTrue(second != first, "TFVC opaque Entra account switch should create a new client");
        assertEquals("Bearer ENTRA_OPAQUE_ACCESS_B", authorizationHeader(second), "TFVC opaque account B auth header");
        String cacheKeys = cacheKeys(factory);
        assertNotContains(cacheKeys, "ENTRA_OPAQUE_ACCESS_A", "TFVC cache key should not contain opaque account A access token");
        assertNotContains(cacheKeys, "ENTRA_OPAQUE_REFRESH_A", "TFVC cache key should not contain opaque account A refresh token");
        assertNotContains(cacheKeys, "Microsoft Entra account", "TFVC cache key should not use generic account name");
      }
    });
  }

  private static void testTfvcFactoryOpaqueOldEntraClientStopsAfterAccountChange() throws Exception {
    withRestPropertiesCleared(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        AtomicReference<Credentials> credentials = new AtomicReference<Credentials>(
            entraCredentials("ENTRA_OPAQUE_OLD_ACCESS", "ENTRA_OPAQUE_OLD_REFRESH", null));
        PluginTfvcClientFactory factory = new PluginTfvcClientFactory(FACTORY_TEST_URI, serverUri -> credentials.get());

        TfvcClient oldClient = factory.clientForPath("$/Project/File.cs");
        credentials.set(entraCredentials("ENTRA_OPAQUE_NEW_ACCESS", "ENTRA_OPAQUE_NEW_REFRESH", null));

        assertAuthorizationUnavailable(oldClient,
            "existing opaque TFVC Entra client must stop after switched account credentials");
      }
    });
  }

	  private static void testTfvcFactoryEntraCredentialsBlockLegacyFallbackWithoutTokenLeak() throws Exception {
	    withRestPropertiesCleared(new ThrowingRunnable() {
	      @Override
	      public void run() throws Exception {
        AtomicReference<Credentials> credentials = new AtomicReference<Credentials>(
            entraCredentials("ENTRA_BLOCK_ACCESS", "ENTRA_BLOCK_REFRESH", null));
        PluginTfvcClientFactory factory = new PluginTfvcClientFactory(FACTORY_TEST_URI, serverUri -> credentials.get());
        String reason = factory.legacyFallbackBlockedReason("$/Project/File.cs");
        assertContains(reason, "Microsoft Entra", "TFVC Entra should block legacy fallback");
        assertNotContains(reason, "ENTRA_BLOCK_ACCESS", "TFVC fallback block reason should not expose access token");
        assertNotContains(reason, "ENTRA_BLOCK_REFRESH", "TFVC fallback block reason should not expose refresh token");

        credentials.set(new Credentials("DOMAIN\\user", "PASSWORD_TEST_VALUE_1", true, Credentials.Type.Alternate));
        assertEquals(null, factory.legacyFallbackBlockedReason("$/Project/File.cs"),
            "alternate credentials should allow legacy fallback");
      }
	    });
	  }

	  private static void testRefreshingEntraProviderIdentityDoesNotRetainTokenSet() throws IOException {
	    String source = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/modern/PluginRestClientSettings.java");
	    assertContains(source, "private final ProviderIdentity providerIdentity",
	        "refreshing Entra provider should store only a non-secret identity snapshot");
	    assertContains(source, "private static final class ProviderIdentity",
	        "refreshing Entra provider should own the non-secret identity snapshot type");
	    assertNotContains(source, "private final EntraOAuthTokenSet providerIdentity",
	        "refreshing Entra provider identity must not retain access/refresh token material");
	  }

	  private static void testTfvcFactoryAccessTokenOnlyNearExpiryStillAppliesUntilExpiry() throws Exception {
    withRestPropertiesCleared(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        AtomicReference<Credentials> credentials = new AtomicReference<Credentials>(
            entraCredentials(
                "ENTRA_ACCESS_TOKEN_NO_REFRESH",
                null,
                "no-refresh@example.invalid",
                Instant.now().plusSeconds(30).getEpochSecond()));
        PluginTfvcClientFactory factory = new PluginTfvcClientFactory(FACTORY_TEST_URI, serverUri -> credentials.get());

        TfvcClient client = factory.clientForPath("$/Project/File.cs");
        assertTrue(client != null, "near-expiry access-token-only Entra credentials should stay usable until expiry");
        assertEquals("Bearer ENTRA_ACCESS_TOKEN_NO_REFRESH", authorizationHeader(client),
            "near-expiry access-token-only auth header");
      }
    });
  }

  private static void testTfvcFactoryPatPriorityOverEntraIsDeterministic() throws Exception {
    withRestPropertiesCleared(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        String accessToken = "ENTRA_ACCESS_TOKEN_TEST_VALUE";
        AtomicReference<Credentials> credentials = new AtomicReference<Credentials>(
            entraCredentials(accessToken, "ENTRA_REFRESH_TOKEN_TEST_VALUE"));
        PluginTfvcClientFactory factory = new PluginTfvcClientFactory(FACTORY_TEST_URI, serverUri -> credentials.get());
        System.setProperty(PluginRestClientSettings.PROP_PAT, "PAT_TEST_VALUE_1");

        TfvcClient client = factory.clientForPath("$/Project/File.cs");
        assertEquals(patHeader("PAT_TEST_VALUE_1"), authorizationHeader(client), "PAT should win over Entra credentials");
      }
    });
  }

  private static void testWitFactoryNoAuthDecisionDoesNotRemainStuckAfterPatAppears() throws Exception {
    withRestPropertiesCleared(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        PluginWitClientFactory factory = new PluginWitClientFactory(FACTORY_TEST_URI, serverUri -> null);
        assertEquals(null, factory.client(), "auto WIT REST without auth");

        System.setProperty(PluginRestClientSettings.PROP_PAT, "PAT_TEST_VALUE_1");
        WitClient client = factory.client();
        assertTrue(client != null, "WIT REST client should become available after PAT appears");
        assertEquals(patHeader("PAT_TEST_VALUE_1"), authorizationHeader(client), "WIT refreshed PAT auth header");
      }
    });
  }

  private static void testWitFactoryTokenRotationRebuildsAuthProviderWithoutExposingToken() throws Exception {
    withRestPropertiesCleared(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        PluginWitClientFactory factory = new PluginWitClientFactory(FACTORY_TEST_URI, serverUri -> null);
        System.setProperty(PluginRestClientSettings.PROP_PAT, "PAT_TEST_VALUE_1");
        WitClient first = factory.client();
        assertEquals(patHeader("PAT_TEST_VALUE_1"), authorizationHeader(first), "WIT initial PAT auth header");

        System.setProperty(PluginRestClientSettings.PROP_PAT, "PAT_TEST_VALUE_2");
        WitClient second = factory.client();
        assertTrue(second != first, "WIT token rotation should create a new client");
        assertEquals(patHeader("PAT_TEST_VALUE_2"), authorizationHeader(second), "WIT rotated PAT auth header");

        String cacheKeys = cacheKeys(factory);
        assertNotContains(cacheKeys, "PAT_TEST_VALUE_1", "WIT cache key should not contain old PAT");
        assertNotContains(cacheKeys, "PAT_TEST_VALUE_2", "WIT cache key should not contain new PAT");
      }
    });
  }

  private static void testWitFactoryEntraCredentialsEnableRestWithoutTokenLeak() throws Exception {
    withRestPropertiesCleared(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        String accessToken = "ENTRA_WIT_ACCESS_TOKEN_TEST_VALUE";
        String refreshToken = "ENTRA_WIT_REFRESH_TOKEN_TEST_VALUE";
        AtomicReference<Credentials> credentials = new AtomicReference<Credentials>(
            entraCredentials(accessToken, refreshToken));
        PluginWitClientFactory factory = new PluginWitClientFactory(FACTORY_TEST_URI, serverUri -> credentials.get());

        WitClient client = factory.client();
        assertTrue(client != null, "Entra credentials should enable WIT REST");
        assertEquals("Bearer " + accessToken, authorizationHeader(client), "WIT Entra credentials auth header");
        assertNotContains(cacheKeys(factory), accessToken, "WIT cache key should not contain Entra access token");
        assertNotContains(cacheKeys(factory), refreshToken, "WIT cache key should not contain Entra refresh token");
      }
    });
  }

  private static void testWitFactoryEntraAccountSwitchRebuildsClientWithoutTokenLeak() throws Exception {
    withRestPropertiesCleared(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        AtomicReference<Credentials> credentials = new AtomicReference<Credentials>(
            entraCredentials("ENTRA_WIT_ACCESS_TOKEN_ACCOUNT_A", "ENTRA_WIT_REFRESH_TOKEN_ACCOUNT_A", "wit-a@example.invalid"));
        PluginWitClientFactory factory = new PluginWitClientFactory(FACTORY_TEST_URI, serverUri -> credentials.get());

        WitClient first = factory.client();
        assertEquals("Bearer ENTRA_WIT_ACCESS_TOKEN_ACCOUNT_A", authorizationHeader(first), "WIT account A auth header");

        credentials.set(entraCredentials(
            "ENTRA_WIT_ACCESS_TOKEN_ACCOUNT_B",
            "ENTRA_WIT_REFRESH_TOKEN_ACCOUNT_B",
            "wit-b@example.invalid"));
        WitClient second = factory.client();
        assertTrue(second != first, "WIT Entra account switch should create a new client");
        assertEquals("Bearer ENTRA_WIT_ACCESS_TOKEN_ACCOUNT_B", authorizationHeader(second), "WIT account B auth header");
        String cacheKeys = cacheKeys(factory);
        assertNotContains(cacheKeys, "ENTRA_WIT_ACCESS_TOKEN_ACCOUNT_A", "WIT cache key should not contain account A access token");
        assertNotContains(cacheKeys, "ENTRA_WIT_ACCESS_TOKEN_ACCOUNT_B", "WIT cache key should not contain account B access token");
        assertNotContains(cacheKeys, "wit-a@example.invalid", "WIT cache key should not expose account A");
        assertNotContains(cacheKeys, "wit-b@example.invalid", "WIT cache key should not expose account B");
      }
    });
  }

  private static void testWitFactoryOldEntraClientStopsAfterAccountChange() throws Exception {
    withRestPropertiesCleared(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        AtomicReference<Credentials> credentials = new AtomicReference<Credentials>(
            entraCredentials("ENTRA_WIT_ACCESS_TOKEN_OLD_ACCOUNT", "ENTRA_WIT_REFRESH_TOKEN_OLD_ACCOUNT", "old-wit@example.invalid"));
        PluginWitClientFactory factory = new PluginWitClientFactory(FACTORY_TEST_URI, serverUri -> credentials.get());

        WitClient oldClient = factory.client();
        credentials.set(entraCredentials(
            "ENTRA_WIT_ACCESS_TOKEN_NEW_ACCOUNT",
            "ENTRA_WIT_REFRESH_TOKEN_NEW_ACCOUNT",
            "new-wit@example.invalid"));

        assertAuthorizationUnavailable(oldClient,
            "existing WIT Entra client must stop after switched account credentials");
      }
    });
  }

  private static void testWitFactoryOldEntraClientStopsAfterCredentialRemoval() throws Exception {
    withRestPropertiesCleared(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        AtomicReference<Credentials> credentials = new AtomicReference<Credentials>(
            entraCredentials("ENTRA_WIT_ACCESS_TOKEN_REMOVED_ACCOUNT", "ENTRA_WIT_REFRESH_TOKEN_REMOVED_ACCOUNT",
                "removed-wit@example.invalid"));
        PluginWitClientFactory factory = new PluginWitClientFactory(FACTORY_TEST_URI, serverUri -> credentials.get());

        WitClient oldClient = factory.client();
        assertEquals("Bearer ENTRA_WIT_ACCESS_TOKEN_REMOVED_ACCOUNT", authorizationHeader(oldClient),
            "WIT initial removable account auth header");
        credentials.set(null);

        assertAuthorizationUnavailable(oldClient,
            "existing WIT Entra client must stop after stored credentials are removed");
      }
    });
  }

  private static void testWitFactoryOpaqueEntraAccountSwitchRebuildsClientWithoutTokenLeak() throws Exception {
    withRestPropertiesCleared(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        AtomicReference<Credentials> credentials = new AtomicReference<Credentials>(
            entraCredentials("ENTRA_WIT_OPAQUE_ACCESS_A", "ENTRA_WIT_OPAQUE_REFRESH_A", null));
        PluginWitClientFactory factory = new PluginWitClientFactory(FACTORY_TEST_URI, serverUri -> credentials.get());

        WitClient first = factory.client();
        assertEquals("Bearer ENTRA_WIT_OPAQUE_ACCESS_A", authorizationHeader(first), "WIT opaque account A auth header");

        credentials.set(entraCredentials("ENTRA_WIT_OPAQUE_ACCESS_B", "ENTRA_WIT_OPAQUE_REFRESH_B", null));
        WitClient second = factory.client();
        assertTrue(second != first, "WIT opaque Entra account switch should create a new client");
        assertEquals("Bearer ENTRA_WIT_OPAQUE_ACCESS_B", authorizationHeader(second), "WIT opaque account B auth header");
        String cacheKeys = cacheKeys(factory);
        assertNotContains(cacheKeys, "ENTRA_WIT_OPAQUE_ACCESS_A", "WIT cache key should not contain opaque account A access token");
        assertNotContains(cacheKeys, "ENTRA_WIT_OPAQUE_REFRESH_A", "WIT cache key should not contain opaque account A refresh token");
        assertNotContains(cacheKeys, "Microsoft Entra account", "WIT cache key should not use generic account name");
      }
    });
  }

  private static void testWitFactoryOpaqueOldEntraClientStopsAfterAccountChange() throws Exception {
    withRestPropertiesCleared(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        AtomicReference<Credentials> credentials = new AtomicReference<Credentials>(
            entraCredentials("ENTRA_WIT_OPAQUE_OLD_ACCESS", "ENTRA_WIT_OPAQUE_OLD_REFRESH", null));
        PluginWitClientFactory factory = new PluginWitClientFactory(FACTORY_TEST_URI, serverUri -> credentials.get());

        WitClient oldClient = factory.client();
        credentials.set(entraCredentials("ENTRA_WIT_OPAQUE_NEW_ACCESS", "ENTRA_WIT_OPAQUE_NEW_REFRESH", null));

        assertAuthorizationUnavailable(oldClient,
            "existing opaque WIT Entra client must stop after switched account credentials");
      }
    });
  }

  private static void testWitFactoryEntraCredentialsBlockLegacyFallbackWithoutTokenLeak() throws Exception {
    withRestPropertiesCleared(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        AtomicReference<Credentials> credentials = new AtomicReference<Credentials>(
            entraCredentials("ENTRA_WIT_BLOCK_ACCESS", "ENTRA_WIT_BLOCK_REFRESH", null));
        PluginWitClientFactory factory = new PluginWitClientFactory(FACTORY_TEST_URI, serverUri -> credentials.get());
        String reason = factory.legacyFallbackBlockedReason();
        assertContains(reason, "Microsoft Entra", "WIT Entra should block legacy fallback");
        assertNotContains(reason, "ENTRA_WIT_BLOCK_ACCESS", "WIT fallback block reason should not expose access token");
        assertNotContains(reason, "ENTRA_WIT_BLOCK_REFRESH", "WIT fallback block reason should not expose refresh token");

        credentials.set(new Credentials("DOMAIN\\user", "PASSWORD_TEST_VALUE_1", true, Credentials.Type.Alternate));
        assertEquals(null, factory.legacyFallbackBlockedReason(), "alternate credentials should allow WIT legacy fallback");
      }
    });
  }

  private static void withRestPropertiesCleared(ThrowingRunnable action) throws Exception {
    String[] names = new String[] {
        PluginRestClientSettings.PROP_ENABLED,
        PluginRestClientSettings.PROP_PROJECT,
        PluginRestClientSettings.PROP_API_VERSION,
        PluginRestClientSettings.PROP_PAT,
        PluginRestClientSettings.PROP_BEARER,
        PluginRestClientSettings.PROP_ENTRA_CLIENT_ID,
        PluginRestClientSettings.PROP_ENTRA_TENANT,
        PluginRestClientSettings.PROP_ENTRA_SCOPE,
        PluginRestClientSettings.PROP_TIMEOUT_SECONDS
    };
    Map<String, String> oldValues = new LinkedHashMap<String, String>();
    for (String name : names) {
      oldValues.put(name, System.getProperty(name));
      System.clearProperty(name);
    }
    try {
      action.run();
    } finally {
      for (Map.Entry<String, String> entry : oldValues.entrySet()) {
        if (entry.getValue() == null) {
          System.clearProperty(entry.getKey());
        } else {
          System.setProperty(entry.getKey(), entry.getValue());
        }
      }
    }
  }

  private static String authorizationHeader(Object client) throws Exception {
    TfvcClientConfig config = clientConfig(client);
    HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("https://dev.azure.example.invalid/"));
    config.getAuthProvider().apply(builder);
    return builder.build().headers().firstValue("Authorization").orElse("");
  }

  private static void assertAuthorizationUnavailable(Object client, String label) throws Exception {
    try {
      authorizationHeader(client);
    } catch (TfvcException expected) {
      assertContains(expected.getMessage(), "Microsoft Entra credentials are unavailable", label);
      return;
    }
    throw new AssertionError(label + " should throw TfvcException");
  }

  private static TfvcClientConfig clientConfig(Object client) throws Exception {
    Field field;
    if (client instanceof RestTfvcClient) {
      field = RestTfvcClient.class.getDeclaredField("config");
    } else if (client instanceof RestWitClient) {
      field = RestWitClient.class.getDeclaredField("config");
    } else {
      throw new AssertionError("unsupported REST client type: " + client);
    }
    field.setAccessible(true);
    return (TfvcClientConfig) field.get(client);
  }

  private static String cacheKeys(Object factory) throws Exception {
    Field field = factory.getClass().getDeclaredField("clientsBySettings");
    field.setAccessible(true);
    return ((Map<?, ?>) field.get(factory)).keySet().toString();
  }

  private static String patHeader(String pat) {
    return "Basic " + Base64.getEncoder().encodeToString((":" + pat).getBytes(StandardCharsets.UTF_8));
  }

  private static String basicHeader(String user, String password) {
    return "Basic " + Base64.getEncoder().encodeToString((user + ":" + password).getBytes(StandardCharsets.UTF_8));
  }

  private static Credentials entraCredentials(String accessToken, String refreshToken) {
    return entraCredentials(accessToken, refreshToken, "user@example.invalid");
  }

  private static Credentials entraCredentials(String accessToken, String refreshToken, String accountName) {
    return entraCredentials(accessToken, refreshToken, accountName, Instant.now().plusSeconds(3600).getEpochSecond());
  }

  private static Credentials entraCredentials(String accessToken, String refreshToken, String accountName, long expiresAtEpochSeconds) {
    EntraOAuthTokenSet tokenSet = new EntraOAuthTokenSet(
        EntraOAuthTokenSet.DEFAULT_TENANT,
        "CLIENT_ID_TEST_VALUE",
        EntraOAuthTokenSet.DEFAULT_SCOPE,
        accessToken,
        refreshToken,
        expiresAtEpochSeconds,
        accountName);
    return EntraOAuthCredentials.create(tokenSet);
  }

  private static void testEntraOAuthDefaultScopeUsesAzureDevOpsResourceId() {
    String expectedScope = "offline_access " + EntraOAuthTokenSet.AZURE_DEVOPS_RESOURCE_ID + "/.default";
    assertEquals(expectedScope, EntraOAuthTokenSet.DEFAULT_SCOPE,
        "default Entra scope should target the Azure DevOps resource ID");
    assertNotContains(EntraOAuthTokenSet.DEFAULT_SCOPE, "https://app.vssps.visualstudio.com",
        "default Entra scope should not target the legacy resource URI");
  }

  private static void testEntraOAuthDefaultScopeDocumentationMatchesSource() throws IOException {
    String readme = source("README.md");
    String expectedScope = "offline_access " + EntraOAuthTokenSet.AZURE_DEVOPS_RESOURCE_ID + "/.default";
    assertContains(readme,
        "`tfsIntegration.tfvc.entra.clientId` / `TFVC_ENTRA_CLIENT_ID`",
        "README should document the Entra client id property/env pair");
    assertContains(readme,
        "`tfsIntegration.tfvc.entra.tenant` / `TFVC_ENTRA_TENANT` (defaults to `organizations`)",
        "README should document the Entra tenant property/env pair and default");
    assertContains(readme,
        "`tfsIntegration.tfvc.entra.scope` / `TFVC_ENTRA_SCOPE` (defaults to `" + expectedScope + "`)",
        "README should document the source default Entra scope");
    assertNotContains(readme,
        "`tfsIntegration.tfvc.entra.scope` / `TFVC_ENTRA_SCOPE` (defaults to `offline_access https://app.vssps.visualstudio.com/.default`)",
        "README should not document the legacy URI-based Entra default scope");
  }

  private static void testVerifierGuardsEntraDefaultScope() throws IOException {
    String standaloneVerifier = source("scripts/verify-standalone-plugin.sh");
    assertContains(standaloneVerifier, "499b84ac-1321-427f-aa17-267ca6975798",
        "standalone verifier should require the Azure DevOps resource-id default scope");
    assertContains(standaloneVerifier, "https://app.vssps.visualstudio.com/.default",
        "standalone verifier should reject the legacy URI-based default scope");
    assertContains(standaloneVerifier, "entra_oauth_token_set_bytecode\" != *\"https://app.vssps.visualstudio.com/.default\"",
        "standalone verifier should reject the legacy scope in EntraOAuthTokenSet bytecode");

    String patchedVerifier = source("scripts/verify-patched-plugin.sh");
    assertContains(patchedVerifier, "EntraOAuthTokenClient\\$TokenResponse.class",
        "patched verifier should require the Entra token response inner class");
    assertContains(patchedVerifier, "entra_oauth_token_client_bytecode",
        "patched verifier should inspect Entra token client bytecode");
    assertContains(patchedVerifier, "entra_oauth_credentials_bytecode",
        "patched verifier should inspect Entra credential bytecode");
    assertContains(patchedVerifier, "refreshing_entra_auth_provider_bytecode",
        "patched verifier should inspect Entra auth provider bytecode");
    assertContains(patchedVerifier, "entra_oauth_token_set_bytecode\" != *\"https://app.vssps.visualstudio.com/.default\"",
        "patched verifier should reject the legacy scope in EntraOAuthTokenSet bytecode");
    assertContains(patchedVerifier, "README Entra default scope",
        "patched verifier should guard README Entra default-scope documentation");
    assertContains(patchedVerifier, "499b84ac-1321-427f-aa17-267ca6975798/.default",
        "patched verifier should require the documented Azure DevOps resource-id default scope");
    assertContains(patchedVerifier, "https://app.vssps.visualstudio.com/.default",
        "patched verifier should reject the documented legacy URI-based default scope");
  }

  private static void testEntraOAuthTenantValidationRejectsMalformedTenant() throws Exception {
    assertEquals(EntraOAuthTokenSet.DEFAULT_TENANT, EntraOAuthTokenSet.requireValidTenant(" "), "blank tenant defaults");
    assertEquals("contoso.onmicrosoft.com", EntraOAuthTokenSet.requireValidTenant(" contoso.onmicrosoft.com "), "domain tenant");
    assertEquals("organizations", EntraOAuthTokenSet.requireValidTenant("organizations"), "organizations tenant");

    assertThrowsTfvcException(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        EntraOAuthTokenSet.requireValidTenant("consumers");
      }
    }, "consumers tenant");
    assertThrowsTfvcException(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        EntraOAuthTokenSet.requireValidTenant("../organizations");
      }
    }, "path traversal tenant");
    assertThrowsTfvcException(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        EntraOAuthTokenSet.requireValidTenant("organizations/oauth2/v2.0/token");
      }
    }, "path injection tenant");
    assertThrowsTfvcException(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        EntraOAuthTokenSet.requireValidTenant("tenant with space");
      }
    }, "space tenant");
  }

  private static void testEntraOAuthStableOpaqueAccountAcceptsRotatedRefresh() {
    long expiresAt = Instant.now().plusSeconds(3600).getEpochSecond();
    EntraOAuthTokenSet initial = new EntraOAuthTokenSet(
        EntraOAuthTokenSet.DEFAULT_TENANT,
        "CLIENT_ID_TEST_VALUE",
        EntraOAuthTokenSet.DEFAULT_SCOPE,
        "OPAQUE_ACCESS_INITIAL_TEST_VALUE",
        "OPAQUE_REFRESH_INITIAL_TEST_VALUE",
        expiresAt,
        "stable-account@example.invalid");
    EntraOAuthTokenSet rotated = new EntraOAuthTokenSet(
        EntraOAuthTokenSet.DEFAULT_TENANT,
        "CLIENT_ID_TEST_VALUE",
        EntraOAuthTokenSet.DEFAULT_SCOPE,
        "OPAQUE_ACCESS_ROTATED_TEST_VALUE",
        "OPAQUE_REFRESH_ROTATED_TEST_VALUE",
        expiresAt,
        "stable-account@example.invalid");

    assertTrue(EntraOAuthCredentials.sameIdentity(initial, rotated),
        "opaque Entra refresh rotation should be accepted when tenant/client/scope/account identity is stable");
    assertTrue(!EntraOAuthCredentials.sameRefreshTarget(initial, rotated),
        "rotated refresh token should not be mistaken for the stale persistence target");
  }

  private static void testEntraOAuthOpaqueTokensDoNotShareGenericAccountCacheKey() {
    EntraOAuthTokenSet first = new EntraOAuthTokenSet(
        EntraOAuthTokenSet.DEFAULT_TENANT,
        "CLIENT_ID_TEST_VALUE",
        EntraOAuthTokenSet.DEFAULT_SCOPE,
        "ENTRA_OPAQUE_ACCESS_A",
        "ENTRA_OPAQUE_REFRESH_A",
        Instant.now().plusSeconds(3600).getEpochSecond(),
        null);
    EntraOAuthTokenSet second = new EntraOAuthTokenSet(
        EntraOAuthTokenSet.DEFAULT_TENANT,
        "CLIENT_ID_TEST_VALUE",
        EntraOAuthTokenSet.DEFAULT_SCOPE,
        "ENTRA_OPAQUE_ACCESS_B",
        "ENTRA_OPAQUE_REFRESH_B",
        Instant.now().plusSeconds(3600).getEpochSecond(),
        null);
    assertTrue(!first.getAccountCacheKey().equals(second.getAccountCacheKey()),
        "opaque Entra tokens without account names must not share the same cache identity");
    assertNotContains(first.getAccountCacheKey(), "ENTRA_OPAQUE", "opaque token cache identity should not leak token text");
    assertNotContains(first.getAccountCacheKey(), "Microsoft Entra account", "opaque token cache identity should not be generic");
  }

  private static void testEntraOAuthRefreshLockUsesNormalizedServerUriWhenAccessible() throws Exception {
    Method refreshLockFor;
    try {
      Class<?> providerClass = Class.forName(
          "org.jetbrains.tfsIntegration.core.tfs.modern.PluginRestClientSettings$RefreshingEntraAuthProvider");
      refreshLockFor = providerClass.getDeclaredMethod("refreshLockFor", URI.class, EntraOAuthTokenSet.class);
    } catch (ClassNotFoundException ignored) {
      return;
    } catch (NoSuchMethodException ignored) {
      return;
    }
    refreshLockFor.setAccessible(true);

    EntraOAuthTokenSet tokenSet = new EntraOAuthTokenSet(
        EntraOAuthTokenSet.DEFAULT_TENANT,
        "CLIENT_ID_TEST_VALUE",
        EntraOAuthTokenSet.DEFAULT_SCOPE,
        "OPAQUE_LOCK_ACCESS_TEST_VALUE",
        "OPAQUE_LOCK_REFRESH_TEST_VALUE",
        Instant.now().plusSeconds(3600).getEpochSecond(),
        "lock-account@example.invalid");
    URI secretBearingUri = URI.create(
        "https://USER_LOCK_TEST:PASSWORD_LOCK_TEST@dev.azure.example.invalid/tfs/DefaultCollection" +
            "?pat=PAT_LOCK_TEST_VALUE#token=TOKEN_LOCK_TEST_VALUE");
    URI normalizedUri = URI.create("https://dev.azure.example.invalid/tfs/DefaultCollection");

    Object secretBearingLock = refreshLockFor.invoke(null, secretBearingUri, tokenSet);
    Object normalizedLock = refreshLockFor.invoke(null, normalizedUri, tokenSet);
    assertTrue(secretBearingLock == normalizedLock,
        "Entra refresh lock should use normalized server URI without user info, query, or fragment");
  }

  private static void testEntraOAuthTokenResponseRequiresAccessTokenAndPreservesRefreshFallback() throws Exception {
    Map<String, Object> missingAccess = new LinkedHashMap<String, Object>();
    missingAccess.put("refresh_token", "REFRESH_TOKEN_TEST_VALUE");
    assertThrowsTfvcException(new ThrowingRunnable() {
      @Override
      public void run() throws Exception {
        EntraOAuthTokenSet.fromTokenResponse(
            EntraOAuthTokenSet.DEFAULT_TENANT,
            "CLIENT_ID_TEST_VALUE",
            EntraOAuthTokenSet.DEFAULT_SCOPE,
            missingAccess,
            null);
      }
    }, "missing access token");

    Map<String, Object> fallbackRefresh = new LinkedHashMap<String, Object>();
    fallbackRefresh.put("access_token", "ACCESS_TOKEN_TEST_VALUE");
    EntraOAuthTokenSet tokenSet = EntraOAuthTokenSet.fromTokenResponse(
        EntraOAuthTokenSet.DEFAULT_TENANT,
        "CLIENT_ID_TEST_VALUE",
        EntraOAuthTokenSet.DEFAULT_SCOPE,
        fallbackRefresh,
        "PREVIOUS_REFRESH_TOKEN_TEST_VALUE");
    assertEquals("PREVIOUS_REFRESH_TOKEN_TEST_VALUE", tokenSet.getRefreshToken(), "refresh token fallback");
  }

  private static void testExceptionMappersRedactSecretUris() {
    URI secretUri = URI.create(
        "https://USER_TEST_VALUE:PASSWORD_TEST_VALUE@dev.azure.example.invalid/org/_apis/tfvc/items"
            + "?pat=PAT_TEST_VALUE&token=TOKEN_TEST_VALUE#access_token=FRAGMENT_TOKEN_TEST_VALUE");

    TfsException tfvc = TfvcPluginExceptionMapper.toTfsException("query item",
        new TfvcHttpException(401, secretUri, "password=BODY_PASSWORD_TEST_VALUE"));
    assertContains(tfvc.getMessage(), "status=401", "TFVC mapper should keep status");
    assertContains(tfvc.getMessage(), "uri=", "TFVC mapper should keep redacted URI context");
    assertNotContains(tfvc.getMessage(), "USER_TEST_VALUE", "TFVC mapper should redact URI user");
    assertNotContains(tfvc.getMessage(), "PASSWORD_TEST_VALUE", "TFVC mapper should redact URI password");
    assertNotContains(tfvc.getMessage(), "PAT_TEST_VALUE", "TFVC mapper should redact URI PAT");
    assertNotContains(tfvc.getMessage(), "TOKEN_TEST_VALUE", "TFVC mapper should redact URI token");
    assertNotContains(tfvc.getMessage(), "FRAGMENT_TOKEN_TEST_VALUE", "TFVC mapper should redact URI fragment token");
    String tfvcStackTrace = stackTrace(tfvc);
    assertContains(tfvcStackTrace, TfvcHttpException.class.getName(),
        "TFVC mapper should keep cause class diagnostics");
    assertContains(tfvcStackTrace, "<redacted>", "TFVC mapper should keep redaction marker in logged cause");
    assertNotContains(tfvcStackTrace, "BODY_PASSWORD_TEST_VALUE", "TFVC mapper should redact cause body");
    assertNotContains(tfvcStackTrace, "USER_TEST_VALUE", "TFVC mapper should redact logged cause URI user");
    assertNotContains(tfvcStackTrace, "PASSWORD_TEST_VALUE", "TFVC mapper should redact logged cause URI password");
    assertNotContains(tfvcStackTrace, "PAT_TEST_VALUE", "TFVC mapper should redact logged cause URI PAT");
    assertTrue(tfvc.getCause() != null && tfvc.getCause().getClass() != TfvcHttpException.class,
        "TFVC mapper should not retain raw HTTP exception cause");

    TfsException wit = WitPluginExceptionMapper.toTfsException("query work items",
        new WitHttpException(403, secretUri, "password=BODY_PASSWORD_TEST_VALUE"));
    assertContains(wit.getMessage(), "status=403", "WIT mapper should keep status");
    assertContains(wit.getMessage(), "uri=", "WIT mapper should keep redacted URI context");
    assertNotContains(wit.getMessage(), "USER_TEST_VALUE", "WIT mapper should redact URI user");
    assertNotContains(wit.getMessage(), "PASSWORD_TEST_VALUE", "WIT mapper should redact URI password");
    assertNotContains(wit.getMessage(), "PAT_TEST_VALUE", "WIT mapper should redact URI PAT");
    assertNotContains(wit.getMessage(), "TOKEN_TEST_VALUE", "WIT mapper should redact URI token");
    assertNotContains(wit.getMessage(), "FRAGMENT_TOKEN_TEST_VALUE", "WIT mapper should redact URI fragment token");
    String witStackTrace = stackTrace(wit);
    assertContains(witStackTrace, WitHttpException.class.getName(),
        "WIT mapper should keep cause class diagnostics");
    assertContains(witStackTrace, "<redacted>", "WIT mapper should keep redaction marker in logged cause");
    assertNotContains(witStackTrace, "BODY_PASSWORD_TEST_VALUE", "WIT mapper should redact cause body");
    assertNotContains(witStackTrace, "USER_TEST_VALUE", "WIT mapper should redact logged cause URI user");
    assertNotContains(witStackTrace, "PASSWORD_TEST_VALUE", "WIT mapper should redact logged cause URI password");
    assertNotContains(witStackTrace, "PAT_TEST_VALUE", "WIT mapper should redact logged cause URI PAT");
    assertTrue(wit.getCause() != null && wit.getCause().getClass() != WitHttpException.class,
        "WIT mapper should not retain raw HTTP exception cause");
  }

  private static void testInstalledVerifierGuardsClassListAndMissingTarget() throws IOException {
    String script = source("scripts/verify-installed-plugin.sh");
    assertContains(script, "required_patched_classes=(", "installed verifier should keep an explicit class list");
    assertContains(script, "required_entra_runtime_ui_classes=(",
        "installed verifier should keep an explicit Entra/runtime UI class list");
    String[] requiredClasses = new String[] {
        "org/jetbrains/tfsIntegration/core/tfs/ModernTfvcVersionControlServer.class",
        "org/jetbrains/tfsIntegration/tfvc/RestTfvcClient.class",
        "org/jetbrains/tfsIntegration/wit/RestWitClient.class",
        "org/jetbrains/tfsIntegration/core/tfs/modern/EntraOAuthCredentials.class",
        "org/jetbrains/tfsIntegration/core/tfs/modern/EntraOAuthTokenClient.class",
        "org/jetbrains/tfsIntegration/core/tfs/modern/EntraOAuthTokenSet.class",
        "org/jetbrains/tfsIntegration/core/tfs/modern/PluginRestClientSettings.class",
        "org/jetbrains/tfsIntegration/core/tfs/modern/WitRelationQueryHydrator.class",
        "org/jetbrains/tfsIntegration/core/tfs/modern/WitRelationUiMapper.class"
    };
    for (int i = 0; i < requiredClasses.length; i++) {
      assertContains(script, requiredClasses[i], "installed verifier required class " + requiredClasses[i]);
    }
    assertContains(script, "required_entra_inner_class_owners=(",
        "installed verifier should derive required Entra inner classes from compiled owners");
    assertContains(script, "org.jetbrains.tfsIntegration.core.tfs.modern.PluginRestClientSettings",
        "installed verifier should require PluginRestClientSettings inner classes");
    assertContains(script, "require_declared_inner_class_entries \"$owner\"",
        "installed verifier should fail when declared runtime inner classes are missing");
    assertContains(script, "for class_file in \"${required_patched_classes[@]}\" \"${required_entra_runtime_ui_classes[@]}\"",
        "installed verifier should check both patched and Entra runtime class lists");
    assertContains(script, "require_jar_entry \"$class_file\"",
        "installed verifier should fail when a required patched class is missing");
    assertContains(script, "Installed plugin status: missing", "installed verifier should report missing installs");
    assertContains(script, "Installed jar SHA-256: <missing>", "installed verifier should avoid hashing missing jars");
    assertBefore(script,
        "if [[ ! -d \"$TARGET_DIR\" || ! -f \"$INSTALLED_JAR\" ]]",
        "[[ -d \"$IDEA_LIB_DIR\" ]]",
        "installed verifier should allow missing plugin targets without requiring an IDE lib directory");
    int missingStatus = script.indexOf("Installed plugin status: missing");
    assertTrue(missingStatus >= 0, "installed verifier missing-target branch should be present");
    String missingBranch = script.substring(missingStatus);
    assertContains(missingBranch, "Status-only mode: missing installed plugin accepted.",
        "installed verifier should keep an explicit status-only success path for missing targets");
    assertContains(missingBranch, "fail \"installed plugin target or jar is missing; use --status-only for inventory-only checks\"",
        "installed verifier should fail missing targets by default");
    assertBefore(missingBranch, "if [[ \"$STATUS_ONLY\" == \"1\" ]]", "exit 0",
        "installed verifier missing-target status-only branch should exit successfully");
    assertBefore(missingBranch, "exit 0", "fail \"installed plugin target or jar is missing; use --status-only for inventory-only checks\"",
        "installed verifier should only fail missing targets after the status-only success branch");
  }

  private static Expression_type0 textExpression(WorkItemField field, OperatorType operator, String value) {
    return textExpression(field.getSerialized(), operator, value);
  }

  private static Expression_type0 textExpression(String field, OperatorType operator, String value) {
    Expression_type0 expression = new Expression_type0();
    expression.setColumn(field);
    expression.setOperator(operator);
    expression.setString(value);
    return expression;
  }

  private static ExtendedItem cleanFile(String serverPath, int localVersion, int latestVersion) {
    ExtendedItem item = new ExtendedItem();
    item.setItemid(42);
    item.setLver(localVersion);
    item.setLatest(latestVersion);
    item.setDid(ExtendedItemMetadataMapper.UNKNOWN_INT);
    item.setType(ItemType.File);
    item.setSitem(serverPath);
    item.setTitem(serverPath);
    item.setLocal("C:/workspace/File.cs");
    item.setChg(change(ChangeType_type0.None));
    return item;
  }

  private static ChangeType change(ChangeType_type0 value) {
    ChangeType change = new ChangeType();
    change.setChangeType_type0(new ChangeType_type0[] { value });
    return change;
  }

  private static void assertNotResolved(ExtendedItem item, String label) {
    assertNotResolved(item, "C:/workspace/File.cs", label);
  }

  private static void assertNotResolved(ExtendedItem item, String localPath, String label) {
    WorkspaceAnnotationVersionResolver.Decision decision =
        WorkspaceAnnotationVersionResolver.resolveCurrentFile(item, localPath);
    assertTrue(!decision.isResolved(), "resolver should reject " + label);
  }

  private static void assertContains(Change change, ChangeType_type0 expected) {
    assertTrue(Arrays.asList(change.getType().getChangeType_type0()).contains(expected),
        "change type should contain " + expected.getValue());
  }

  private static void assertContains(String value, String expected, String label) {
    assertTrue(value != null && value.contains(expected), label);
  }

  private static void assertNotContains(Change change, ChangeType_type0 unexpected) {
    assertTrue(!Arrays.asList(change.getType().getChangeType_type0()).contains(unexpected),
        "change type should not contain " + unexpected.getValue());
  }

  private static void assertNotContains(ChangeType change, ChangeType_type0 unexpected) {
    assertTrue(!Arrays.asList(change.getChangeType_type0()).contains(unexpected),
        "change type should not contain " + unexpected.getValue());
  }

  private static void assertNotContains(String value, String unexpected, String label) {
    assertTrue(value == null || !value.contains(unexpected), label);
  }

  private static void assertBefore(String text, String first, String second, String label) {
    int firstIndex = text == null ? -1 : text.indexOf(first);
    int secondIndex = text == null ? -1 : text.indexOf(second);
    assertTrue(firstIndex >= 0 && secondIndex >= 0 && firstIndex < secondIndex,
        label + ": expected [" + first + "] before [" + second + "] but indexes were "
            + firstIndex + " and " + secondIndex);
  }

  private static void assertEquals(Object expected, Object actual, String label) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      throw new AssertionError(label + ": expected=" + expected + " actual=" + actual);
    }
  }

  private static void assertTrue(boolean value, String label) {
    if (!value) {
      throw new AssertionError(label);
    }
  }

  private static void assertThrowsTfvcException(ThrowingRunnable action, String label) throws Exception {
    try {
      action.run();
    } catch (TfvcException expected) {
      return;
    }
    throw new AssertionError(label + " should throw TfvcException");
  }

  private static String source(String path) throws IOException {
    return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
  }

  private static String stackTrace(Throwable throwable) {
    StringWriter writer = new StringWriter();
    throwable.printStackTrace(new PrintWriter(writer));
    return writer.toString();
  }

  private interface ThrowingRunnable {
    void run() throws Exception;
  }
}
