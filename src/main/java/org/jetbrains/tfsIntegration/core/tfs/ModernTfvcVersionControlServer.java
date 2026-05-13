package org.jetbrains.tfsIntegration.core.tfs;

import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vcs.FilePath;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Annotation;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Changeset;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.CheckinNoteFieldDefinition;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.DeletedState;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ExtendedItem;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Item;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemSpec;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.RecursionType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.VersionSpec;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.VersionControlLabel;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Workspace;
import com.microsoft.schemas.teamfoundation._2005._06.workitemtracking.clientservices._03.Query_type0E;
import java.io.OutputStream;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.TfvcHistoryDiagnostics;
import org.jetbrains.tfsIntegration.core.TfsBeansHolder;
import org.jetbrains.tfsIntegration.core.tfs.modern.ExtendedItemMetadataMapper;
import org.jetbrains.tfsIntegration.core.tfs.modern.PluginTfvcClientFactory;
import org.jetbrains.tfsIntegration.core.tfs.modern.PluginWitClientFactory;
import org.jetbrains.tfsIntegration.core.tfs.modern.RestDownloadKey;
import org.jetbrains.tfsIntegration.core.tfs.modern.SoapTfvcMapper;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfvcClientProvider;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfvcPluginExceptionMapper;
import org.jetbrains.tfsIntegration.core.tfs.modern.WitClientProvider;
import org.jetbrains.tfsIntegration.core.tfs.modern.WitPluginExceptionMapper;
import org.jetbrains.tfsIntegration.core.tfs.modern.WitRelationQueryHydrator;
import org.jetbrains.tfsIntegration.core.tfs.modern.WitRelationUiMapper;
import org.jetbrains.tfsIntegration.core.tfs.modern.WitWorkItemMapper;
import org.jetbrains.tfsIntegration.core.tfs.modern.WorkItemQueryWiqlMapper;
import org.jetbrains.tfsIntegration.core.tfs.version.ChangesetVersionSpec;
import org.jetbrains.tfsIntegration.core.tfs.version.DateVersionSpec;
import org.jetbrains.tfsIntegration.core.tfs.version.LatestVersionSpec;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItem;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItemField;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.ui.WorkItemRelationRow;
import org.jetbrains.tfsIntegration.ui.WorkItemsQueryResult;
import org.jetbrains.tfsIntegration.tfvc.Page;
import org.jetbrains.tfsIntegration.tfvc.PageRequest;
import org.jetbrains.tfsIntegration.tfvc.TfvcChange;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangeset;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetQuery;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetRef;
import org.jetbrains.tfsIntegration.tfvc.TfvcClient;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;
import org.jetbrains.tfsIntegration.tfvc.TfvcHttpException;
import org.jetbrains.tfsIntegration.tfvc.TfvcUnsupportedOperationException;
import org.jetbrains.tfsIntegration.tfvc.TfvcItem;
import org.jetbrains.tfsIntegration.tfvc.TfvcLabel;
import org.jetbrains.tfsIntegration.tfvc.TfvcVersionDescriptor;
import org.jetbrains.tfsIntegration.webservice.TfsRequestManager;
import org.jetbrains.tfsIntegration.wit.WitClient;
import org.jetbrains.tfsIntegration.wit.WitHttpException;
import org.jetbrains.tfsIntegration.wit.WitQueryResult;
import org.jetbrains.tfsIntegration.wit.WitSavedQuery;
import org.jetbrains.tfsIntegration.wit.WitUnsupportedOperationException;
import org.jetbrains.tfsIntegration.wit.WitWorkItem;

public class ModernTfvcVersionControlServer extends VersionControlServer {
  private static final Logger LOG = Logger.getInstance(ModernTfvcVersionControlServer.class);
  private static final int CHANGE_PAGE_SIZE = 256;
  private static final int CHANGESET_PAGE_SIZE = 256;
  private static final int CHANGESET_EMBEDDED_CHANGE_LIMIT = 1000;
  private static final int CHANGESET_CHANGE_LIMIT = 1000;
  private static final int EXTENDED_ITEM_BATCH_SIZE = 200;
  private static final int LABEL_PAGE_SIZE = 100;
  private static final int STATUS_EXTENDED_ENRICH_LIMIT = 512;
  private static final int WORK_ITEM_BATCH_SIZE = 200;

  private final TfvcClientProvider clientFactory;
  private final WitClientProvider witClientFactory;
  private final URI serverUri;
  private final Map<Integer, String> restItemPathsById = new ConcurrentHashMap<Integer, String>();

  public ModernTfvcVersionControlServer(URI uri, TfsBeansHolder beans, String instanceId) {
    this(uri, beans, instanceId, new PluginTfvcClientFactory(uri), new PluginWitClientFactory(uri));
  }

  ModernTfvcVersionControlServer(URI uri, TfsBeansHolder beans, String instanceId, TfvcClientProvider clientFactory) {
    this(uri, beans, instanceId, clientFactory, new PluginWitClientFactory(uri));
  }

  ModernTfvcVersionControlServer(URI uri,
                                 TfsBeansHolder beans,
                                 String instanceId,
                                 TfvcClientProvider clientFactory,
                                 WitClientProvider witClientFactory) {
    super(uri, beans, instanceId);
    this.serverUri = uri;
    this.clientFactory = clientFactory;
    this.witClientFactory = witClientFactory;
  }

  public boolean canUseRestForPath(String serverPath) {
    return isServerPath(serverPath) && clientFactory.clientForPath(serverPath) != null;
  }

  @Nullable
  public TfvcClient getRestClientForPath(String serverPath) {
    return isServerPath(serverPath) ? clientFactory.clientForPath(serverPath) : null;
  }

  public void rememberRestItemPath(TfvcItem item, String fallbackPath) {
    registerRestItemPath(item, fallbackPath);
  }

  @Override
  public Item queryItemById(int itemId,
                            int changeset,
                            boolean generateDownloadUrl,
                            Object projectOrComponent,
                            String progressTitle) throws TfsException {
    if (itemId <= 0) {
      return null;
    }
    String serverPath = restItemPathsById.get(itemId);
    String legacyFallbackBlockedReason = legacyFallbackBlockedReason(serverPath);
    if (!isServerPath(serverPath) || changeset <= 0) {
      guardTfvcLegacyFallback("query item by id", serverPath, "REST item path or changeset is unavailable.",
          legacyFallbackBlockedReason);
      return super.queryItemById(itemId, changeset, generateDownloadUrl, projectOrComponent, progressTitle);
    }
    TfvcClient client = clientFactory.clientForPath(serverPath);
    if (client == null) {
      guardTfvcLegacyFallback("query item by id", serverPath, "REST client is unavailable.",
          legacyFallbackBlockedReason);
      return super.queryItemById(itemId, changeset, generateDownloadUrl, projectOrComponent, progressTitle);
    }
    try {
      TfvcItem item = client.getItem(serverPath, TfvcVersionDescriptor.changeset(changeset), false);
      registerRestItemPath(item, serverPath);
      if (LOG.isDebugEnabled()) {
        LOG.debug("TFVC REST queryItemById via history path: itemId=" + itemId + " cs=" + changeset);
      }
      return SoapTfvcMapper.toSoapItem(item, generateDownloadUrl, itemId);
    } catch (TfvcUnsupportedOperationException e) {
      guardTfvcLegacyFallback("query item by id", serverPath, e.getMessage(), legacyFallbackBlockedReason);
      return super.queryItemById(itemId, changeset, generateDownloadUrl, projectOrComponent, progressTitle);
    } catch (TfvcHttpException e) {
      if (e.getStatusCode() == 404) {
        guardTfvcLegacyFallback("query item by id", serverPath, "REST item was not found.",
            legacyFallbackBlockedReason);
        return super.queryItemById(itemId, changeset, generateDownloadUrl, projectOrComponent, progressTitle);
      }
      throw TfvcPluginExceptionMapper.toTfsException("query item by id " + itemId, e);
    } catch (Exception e) {
      throw TfvcPluginExceptionMapper.toTfsException("query item by id " + itemId, e);
    }
  }

  @Nullable
  @Override
  public Item queryItem(String workspaceName,
                        String ownerName,
                        String itemServerPath,
                        VersionSpec versionSpec,
                        DeletedState deletedState,
                        boolean generateDownloadUrl,
                        Object projectOrComponent,
                        String progressTitle) throws TfsException {
    TfvcVersionDescriptor version = versionDescriptor(versionSpec);
    String legacyFallbackBlockedReason = legacyFallbackBlockedReason(itemServerPath);
    if (version == null || deletedState == DeletedState.Deleted) {
      guardTfvcLegacyFallback("query item", itemServerPath, "Version/deleted-state shape is not supported by REST.",
          legacyFallbackBlockedReason);
      return super.queryItem(workspaceName, ownerName, itemServerPath, versionSpec, deletedState,
          generateDownloadUrl, projectOrComponent, progressTitle);
    }
    if (!isServerPath(itemServerPath)) {
      guardTfvcLegacyFallback("query item", itemServerPath, "TFVC server path is unavailable.",
          legacyFallbackBlockedReason);
      return super.queryItem(workspaceName, ownerName, itemServerPath, versionSpec, deletedState,
          generateDownloadUrl, projectOrComponent, progressTitle);
    }
    TfvcClient client = clientFactory.clientForPath(itemServerPath);
    if (client == null) {
      guardTfvcLegacyFallback("query item", itemServerPath, "REST client is unavailable.",
          legacyFallbackBlockedReason);
      return super.queryItem(workspaceName, ownerName, itemServerPath, versionSpec, deletedState,
          generateDownloadUrl, projectOrComponent, progressTitle);
    }
    try {
      TfvcItem item = client.getItem(itemServerPath, version, false);
      registerRestItemPath(item, itemServerPath);
      if (LOG.isDebugEnabled()) {
        LOG.debug("TFVC REST queryItem: found=" + (item != null) + " cs=" + safeVersion(item));
      }
      return SoapTfvcMapper.toSoapItem(item, generateDownloadUrl);
    } catch (Exception e) {
      throw TfvcPluginExceptionMapper.toTfsException("query item", e);
    }
  }

  @Override
  public List queryItems(ItemSpec itemSpec, VersionSpec versionSpec, Object projectOrComponent, String progressTitle)
      throws TfsException {
    TfvcVersionDescriptor version = versionDescriptor(versionSpec);
    String path = itemSpec == null ? null : itemSpec.getItem();
    String legacyFallbackBlockedReason = legacyFallbackBlockedReason(path);
    if (version == null || path == null || !isServerPath(path) || itemSpec.getDid() != Integer.MIN_VALUE) {
      guardTfvcLegacyFallback("query items", path, "Item spec is not supported by REST.",
          legacyFallbackBlockedReason);
      return super.queryItems(itemSpec, versionSpec, projectOrComponent, progressTitle);
    }
    TfvcClient client = clientFactory.clientForPath(path);
    if (client == null) {
      guardTfvcLegacyFallback("query items", path, "REST client is unavailable.", legacyFallbackBlockedReason);
      return super.queryItems(itemSpec, versionSpec, projectOrComponent, progressTitle);
    }
    try {
      RecursionType recursionType = itemSpec.getRecurse();
      if (recursionType == null || recursionType == RecursionType.None) {
        Item item = SoapTfvcMapper.toSoapItem(client.getItem(path, version, false), false);
        return item == null ? Collections.emptyList() : Collections.singletonList(item);
      }
      Page<TfvcItem> page = client.listItems(path, recursionName(recursionType), version, PageRequest.first(CHANGESET_PAGE_SIZE));
      List<Item> result = new ArrayList<Item>();
      String previousFingerprint = null;
      while (true) {
        ProgressManager.checkCanceled();
        String fingerprint = itemPageFingerprint(page.getValues());
        if (previousFingerprint != null && previousFingerprint.equals(fingerprint)) {
          throw new TfvcException("query items pagination did not advance for " +
              TfvcHistoryDiagnostics.pathMarker(path));
        }
        previousFingerprint = fingerprint;
        for (TfvcItem tfvcItem : page.getValues()) {
          result.add(SoapTfvcMapper.toSoapItem(tfvcItem, false));
        }
        if (!page.hasMore()) {
          break;
        }
        if (page.getValues().isEmpty()) {
          throw new TfvcException("query items pagination returned an empty continuation for " +
              TfvcHistoryDiagnostics.pathMarker(path));
        }
        page = client.listItems(path, recursionName(recursionType), version, page.nextRequest());
      }
      if (LOG.isDebugEnabled()) {
        LOG.debug("TFVC REST queryItems: count=" + result.size());
      }
      return result;
    } catch (ProcessCanceledException e) {
      throw e;
    } catch (Exception e) {
      throw TfvcPluginExceptionMapper.toTfsException("query items", e);
    }
  }

  @Override
  public List getChildItems(String parentServerItem, boolean foldersOnly, Object projectOrComponent, String progressTitle)
      throws TfsException {
    String legacyFallbackBlockedReason = legacyFallbackBlockedReason(parentServerItem);
    TfvcClient client = clientFactory.clientForPath(parentServerItem);
    if (client == null || foldersOnly) {
      guardTfvcLegacyFallback("query child items", parentServerItem,
          foldersOnly ? "Folders-only query is not supported by REST." : "REST client is unavailable.",
          legacyFallbackBlockedReason);
      return super.getChildItems(parentServerItem, foldersOnly, projectOrComponent, progressTitle);
    }
    try {
      Page<TfvcItem> page = client.listItems(parentServerItem, "OneLevel", TfvcVersionDescriptor.latest(),
          PageRequest.first(CHANGESET_PAGE_SIZE));
      List<Item> result = new ArrayList<Item>();
      String previousFingerprint = null;
      while (true) {
        ProgressManager.checkCanceled();
        String fingerprint = itemPageFingerprint(page.getValues());
        if (previousFingerprint != null && previousFingerprint.equals(fingerprint)) {
          throw new TfvcException("query child items pagination did not advance for " +
              TfvcHistoryDiagnostics.pathMarker(parentServerItem));
        }
        previousFingerprint = fingerprint;
        for (TfvcItem tfvcItem : page.getValues()) {
          result.add(SoapTfvcMapper.toSoapItem(tfvcItem, false));
        }
        if (!page.hasMore()) {
          break;
        }
        if (page.getValues().isEmpty()) {
          throw new TfvcException("query child items pagination returned an empty continuation for " +
              TfvcHistoryDiagnostics.pathMarker(parentServerItem));
        }
        page = client.listItems(parentServerItem, "OneLevel", TfvcVersionDescriptor.latest(), page.nextRequest());
      }
      if (LOG.isDebugEnabled()) {
        LOG.debug("TFVC REST getChildItems: count=" + result.size());
      }
      return result;
    } catch (ProcessCanceledException e) {
      throw e;
    } catch (Exception e) {
      throw TfvcPluginExceptionMapper.toTfsException("query child items", e);
    }
  }

  @Override
  public ExtendedItemsAndPendingChanges getExtendedItemsAndPendingChanges(String workspaceName,
                                                                          String ownerName,
                                                                          List itemSpecs,
                                                                          ItemType itemType,
                                                                          Object projectOrComponent,
                                                                          String progressTitle) throws TfsException {
    String legacyFallbackBlockedReason = legacyFallbackBlockedReason(firstItemSpecPath(itemSpecs));
    guardTfvcLegacyFallback("query local status", firstItemSpecPath(itemSpecs),
        "Local status still requires legacy TFVC workspace state.", legacyFallbackBlockedReason);
    ExtendedItemsAndPendingChanges legacy = super.getExtendedItemsAndPendingChanges(workspaceName, ownerName, itemSpecs,
        itemType, projectOrComponent, progressTitle);
    return tryEnrichStatusMetadata(legacy, itemSpecs);
  }

  @Override
  public Workspace[] queryWorkspaces(String computer, Object projectOrComponent, boolean force) throws TfsException {
    guardTfvcLegacyFallback("query workspaces", null, "Workspace discovery requires legacy TFVC SOAP.",
        legacyFallbackBlockedReason(null));
    return super.queryWorkspaces(computer, projectOrComponent, force);
  }

  @Override
  public List<CheckinNoteFieldDefinition> queryCheckinNoteDefinition(Collection<String> teamProjects,
                                                                     Object projectOrComponent,
                                                                     String progressTitle) throws TfsException {
    String serverPath = firstValue(teamProjects);
    guardTfvcLegacyFallback("query check-in note definition", serverPath,
        "Check-in note definitions require legacy TFVC SOAP.", legacyFallbackBlockedReason(serverPath));
    return super.queryCheckinNoteDefinition(teamProjects, projectOrComponent, progressTitle);
  }

  private ExtendedItemsAndPendingChanges tryEnrichStatusMetadata(ExtendedItemsAndPendingChanges legacy,
                                                                List itemSpecs) throws TfsException {
    if (!canSafelyEnrichStatusItems(itemSpecs, legacy.extendedItems)) {
      return legacy;
    }
    try {
      int enriched = enrichExtendedItemsFromRest(legacy.extendedItems, STATUS_EXTENDED_ENRICH_LIMIT);
      if (LOG.isDebugEnabled()) {
        LOG.debug("TFVC REST status metadata enrichment: enriched=" + enriched +
            " legacyExtended=" + legacy.extendedItems.size() +
            " pending=" + legacy.pendingChanges.size());
      }
      return legacy;
    } catch (TfvcUnsupportedOperationException e) {
      if (LOG.isDebugEnabled()) {
        LOG.debug("TFVC REST status metadata enrichment unsupported; keeping legacy status metadata.");
      }
      return legacy;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw TfvcPluginExceptionMapper.toTfsException("enrich status item metadata", e);
    } catch (Exception e) {
      if (LOG.isDebugEnabled()) {
        LOG.debug("TFVC REST status metadata enrichment failed; keeping legacy status metadata: " +
            e.getClass().getName());
      }
      return legacy;
    }
  }

  @Override
  public ExtendedItem getExtendedItem(String workspaceName,
                                      String ownerName,
                                      FilePath localPath,
                                      RecursionType recursionType,
                                      DeletedState deletedState,
                                      Object projectOrComponent,
                                      String progressTitle) throws TfsException {
    if (recursionType != null && recursionType != RecursionType.None) {
      guardTfvcLegacyFallback("query extended item", null, "Recursive local extended item query is not supported by REST.",
          legacyFallbackBlockedReason(null));
      return super.getExtendedItem(workspaceName, ownerName, localPath, recursionType, deletedState,
          projectOrComponent, progressTitle);
    }
    List<FilePath> paths = Collections.singletonList(localPath);
    Map result = getExtendedItems(workspaceName, ownerName, paths, deletedState, projectOrComponent, progressTitle);
    return (ExtendedItem) result.get(localPath);
  }

  @Override
  public Map getExtendedItems(String workspaceName,
                              String ownerName,
                              List paths,
                              DeletedState deletedState,
                              Object projectOrComponent,
                              String progressTitle) throws TfsException {
    if (paths == null || paths.isEmpty()) {
      return Collections.emptyMap();
    }
    String legacyFallbackBlockedReason = legacyFallbackBlockedReason(null);
    if (deletedState == DeletedState.Deleted) {
      guardTfvcLegacyFallback("query extended items", null, "Deleted-state local extended item query is not supported by REST.",
          legacyFallbackBlockedReason);
      return super.getExtendedItems(workspaceName, ownerName, paths, deletedState, projectOrComponent, progressTitle);
    }
    Map serverPathsByLocalPath = resolveServerPathsByLocalPath(workspaceName, ownerName, paths, projectOrComponent,
        legacyFallbackBlockedReason != null);
    if (serverPathsByLocalPath.size() != paths.size() || !hasSingleTeamProject(serverPathsByLocalPath.values())) {
      guardTfvcLegacyFallback("query extended items", firstValue(serverPathsByLocalPath.values()),
          "Local paths could not be mapped to one TFVC team project.", legacyFallbackBlockedReason);
      return super.getExtendedItems(workspaceName, ownerName, paths, deletedState, projectOrComponent, progressTitle);
    }
    String firstServerPath = firstValue(serverPathsByLocalPath.values());
    legacyFallbackBlockedReason = combineLegacyFallbackBlockedReasons(legacyFallbackBlockedReason,
        legacyFallbackBlockedReason(firstServerPath));
    TfvcClient client = clientFactory.clientForPath(firstServerPath);
    if (client == null) {
      guardTfvcLegacyFallback("query extended items", firstServerPath, "REST client is unavailable.",
          legacyFallbackBlockedReason);
      return super.getExtendedItems(workspaceName, ownerName, paths, deletedState, projectOrComponent, progressTitle);
    }

    Map restItemsByPath;
    try {
      restItemsByPath = loadItemsBatch(client, new ArrayList(serverPathsByLocalPath.values()));
    } catch (TfvcUnsupportedOperationException e) {
      if (LOG.isDebugEnabled()) {
        LOG.debug("TFVC REST getExtendedItems metadata endpoint unsupported; falling back to legacy.");
      }
      guardTfvcLegacyFallback("query extended items", firstServerPath, e.getMessage(), legacyFallbackBlockedReason);
      return super.getExtendedItems(workspaceName, ownerName, paths, deletedState, projectOrComponent, progressTitle);
    } catch (Exception e) {
      throw TfvcPluginExceptionMapper.toTfsException("query extended item metadata", e);
    }

    Map legacy = legacyExtendedItemsOrEmpty(workspaceName, ownerName, paths, deletedState, projectOrComponent,
        progressTitle, legacyFallbackBlockedReason);
    Map result = new LinkedHashMap();
    int enriched = 0;
    for (Object pathObject : paths) {
      FilePath localPath = (FilePath) pathObject;
      String serverPath = (String) serverPathsByLocalPath.get(localPath);
      TfvcItem restItem = (TfvcItem) restItemsByPath.get(ExtendedItemMetadataMapper.key(serverPath));
      ExtendedItem legacyItem = legacy == null ? null : (ExtendedItem) legacy.get(localPath);
      if (restItem == null) {
        result.put(localPath, ExtendedItemMetadataMapper.hasLocalPendingState(legacyItem) ? legacyItem : null);
        continue;
      }
      registerRestItemPath(restItem, serverPath);
      ExtendedItem merged = ExtendedItemMetadataMapper.mergeServerMetadata(legacyItem, restItem);
      if (merged != null && merged.getLocal() == null) {
        merged.setLocal(VersionControlPath.toTfsRepresentation(localPath));
      }
      result.put(localPath, merged);
      enriched++;
    }
    if (LOG.isDebugEnabled()) {
      LOG.debug("TFVC REST getExtendedItems metadata: requested=" + paths.size() + " enriched=" + enriched);
    }
    return result;
  }

  @Override
  public Changeset queryChangeset(int changesetId, Object projectOrComponent, String progressTitle) throws TfsException {
    return queryChangeset(changesetId, null, projectOrComponent, progressTitle);
  }

  public Changeset queryChangeset(int changesetId,
                                  String serverPath,
                                  Object projectOrComponent,
                                  String progressTitle) throws TfsException {
    String legacyFallbackBlockedReason = legacyFallbackBlockedReason(serverPath);
    TfvcClient client = clientFactory.clientForPath(serverPath);
    if (client == null && serverPath != null) {
      client = clientFactory.clientForPath(null);
      legacyFallbackBlockedReason = combineLegacyFallbackBlockedReasons(legacyFallbackBlockedReason,
          legacyFallbackBlockedReason(null));
    }
    if (client == null) {
      guardTfvcLegacyFallback("query changeset", serverPath, "REST client is unavailable.",
          legacyFallbackBlockedReason);
      return super.queryChangeset(changesetId, projectOrComponent, progressTitle);
    }
    try {
      TfvcChangeset metadata = client.getChangeset(changesetId, 0, false, true);
      List<TfvcChange> changes = loadChangesetChangesWithEmbeddedFallback(client, changesetId);
      registerRestChangeItemPaths(changes);
      if (LOG.isDebugEnabled()) {
         LOG.debug("TFVC REST queryChangeset: changeset=" + changesetId
             + " changes=" + changes.size()
             + " pathAware=" + isServerPath(serverPath));
      }
      return SoapTfvcMapper.toSoapChangeset(metadata, changes, false);
    } catch (Exception e) {
      throw TfvcPluginExceptionMapper.toTfsException("query changeset " + changesetId, e);
    }
  }

  @Override
  public List<VersionControlLabel> queryLabels(String labelName,
                                               String labelScope,
                                               String owner,
                                               boolean includeItems,
                                               String filterItem,
                                               VersionSpec filterItemVersion,
                                               boolean includeDownloadInfo,
                                               Object projectOrComponent,
                                               String progressTitle) throws TfsException {
    String legacyFallbackBlockedReason = legacyFallbackBlockedReason(filterItem);
    if (hasText(filterItem) || filterItemVersion != null) {
      guardTfvcLegacyFallback("query labels", filterItem, "Label item/version filter is not supported by REST.",
          legacyFallbackBlockedReason);
      return super.queryLabels(labelName, labelScope, owner, includeItems, filterItem, filterItemVersion,
          includeDownloadInfo, projectOrComponent, progressTitle);
    }
    String clientPath = isServerPath(labelScope) ? labelScope : null;
    legacyFallbackBlockedReason = combineLegacyFallbackBlockedReasons(legacyFallbackBlockedReason,
        legacyFallbackBlockedReason(clientPath));
    TfvcClient client = clientFactory.clientForPath(clientPath);
    if (client == null) {
      guardTfvcLegacyFallback("query labels", clientPath, "REST client is unavailable.",
          legacyFallbackBlockedReason);
      return super.queryLabels(labelName, labelScope, owner, includeItems, filterItem, filterItemVersion,
          includeDownloadInfo, projectOrComponent, progressTitle);
    }
    try {
      List<TfvcLabel> labels = loadAllLabels(client, labelScope, labelName, owner);
      List<VersionControlLabel> result = new ArrayList<VersionControlLabel>();
      for (TfvcLabel label : labels) {
        List<TfvcItem> items = includeItems ? loadAllLabelItems(client, label.getId()) : null;
        result.add(SoapTfvcMapper.toSoapLabel(label, items, includeDownloadInfo));
      }
      if (LOG.isDebugEnabled()) {
        LOG.debug("TFVC REST queryLabels: labels=" + result.size() + " includeItems=" + includeItems);
      }
      return result;
    } catch (TfvcUnsupportedOperationException e) {
      if (LOG.isDebugEnabled()) {
        LOG.debug("TFVC REST queryLabels unsupported; falling back to legacy label query.");
      }
      guardTfvcLegacyFallback("query labels", clientPath, e.getMessage(), legacyFallbackBlockedReason);
      return super.queryLabels(labelName, labelScope, owner, includeItems, filterItem, filterItemVersion,
          includeDownloadInfo, projectOrComponent, progressTitle);
    } catch (Exception e) {
      throw TfvcPluginExceptionMapper.toTfsException("query labels", e);
    }
  }

  @Override
  public Collection<Annotation> queryAnnotations(String annotationName,
                                                 String serverItem,
                                                 Object projectOrComponent,
                                                 String progressTitle,
                                                 boolean force) throws TfsException {
    guardTfvcLegacyFallback("query annotations", serverItem, "TFVC annotations require legacy SOAP.",
        legacyFallbackBlockedReason(serverItem));
    return super.queryAnnotations(annotationName, serverItem, projectOrComponent, progressTitle, force);
  }

  @Override
  public void createAnnotation(String serverItem,
                               String annotationName,
                               String annotationValue,
                               Object projectOrComponent,
                               String progressTitle) throws TfsException {
    guardTfvcLegacyFallback("create annotation", serverItem, "TFVC annotations require legacy SOAP.",
        legacyFallbackBlockedReason(serverItem));
    super.createAnnotation(serverItem, annotationName, annotationValue, projectOrComponent, progressTitle);
  }

  @Override
  public void deleteAnnotation(String serverItem,
                               String annotationName,
                               Object projectOrComponent,
                               String progressTitle) throws TfsException {
    guardTfvcLegacyFallback("delete annotation", serverItem, "TFVC annotations require legacy SOAP.",
        legacyFallbackBlockedReason(serverItem));
    super.deleteAnnotation(serverItem, annotationName, projectOrComponent, progressTitle);
  }

  @Override
  public List<WorkItem> queryWorkItems(Query_type0E query, Object projectOrComponent, String progressTitle)
      throws TfsException {
    WorkItemQueryWiqlMapper.Decision decision = WorkItemQueryWiqlMapper.map(query);
    String legacyFallbackBlockedReason = witLegacyFallbackBlockedReason();
    if (!decision.isSupported()) {
      if (legacyFallbackBlockedReason != null) {
        throw new TfsException(
            "WIT REST query is not supported by Microsoft Entra REST-only authentication: " + decision.getReason());
      }
      if (LOG.isDebugEnabled()) {
        LOG.debug("WIT REST queryWorkItems unsupported query shape: " + decision.getReason());
      }
      return super.queryWorkItems(query, projectOrComponent, progressTitle);
    }
    try {
      return queryWorkItemsByWiql(decision.getWiql(), projectOrComponent, progressTitle);
    } catch (WitUnsupportedOperationException e) {
      legacyFallbackBlockedReason = combineLegacyFallbackBlockedReasons(legacyFallbackBlockedReason,
          witLegacyFallbackBlockedReason());
      if (legacyFallbackBlockedReason != null) {
        throw new TfsException(
            "WIT REST query is not supported by Microsoft Entra REST-only authentication: " + e.getMessage(), e);
      }
      if (LOG.isDebugEnabled()) {
        LOG.debug("WIT REST queryWorkItems unsupported; falling back to legacy work item SOAP query.");
      }
      return super.queryWorkItems(query, projectOrComponent, progressTitle);
    }
  }

  public List<WorkItem> queryWorkItemsByWiql(String wiql, Object projectOrComponent, String progressTitle)
      throws TfsException, WitUnsupportedOperationException {
    WitClient client = witClient(projectOrComponent);
    if (client == null) {
      throw new WitUnsupportedOperationException("WIT REST client is not available.");
    }
    if (!hasText(wiql)) {
      throw new WitUnsupportedOperationException("WIQL query is blank.");
    }
    try {
      WitQueryResult queryResult = client.queryByWiql(wiql, 0);
      if (!isFlatWorkItemQuery(queryResult)) {
        throw new WitUnsupportedOperationException("Only flat WIT query results are supported by the REST bridge.");
      }
      List<Integer> ids = queryResult.getWorkItemIds();
      Collections.sort(ids);
      List<WorkItem> result = hydrateWorkItems(client, ids);
      if (LOG.isDebugEnabled()) {
        LOG.debug("WIT REST queryWorkItems: ids=" + ids.size() + " returned=" + result.size());
      }
      return result;
    } catch (WitUnsupportedOperationException e) {
      throw e;
    } catch (WitHttpException e) {
      throw WitPluginExceptionMapper.toTfsException("query work items", e);
    } catch (Exception e) {
      throw WitPluginExceptionMapper.toTfsException("query work items", e);
    }
  }

  public WorkItemsQueryResult queryWorkItemRelationsByWiql(String wiql, Object projectOrComponent, String progressTitle)
      throws TfsException, WitUnsupportedOperationException {
    WitClient client = witClient(projectOrComponent);
    if (client == null) {
      throw new WitUnsupportedOperationException("WIT REST client is not available.");
    }
    if (!hasText(wiql)) {
      throw new WitUnsupportedOperationException("WIQL query is blank.");
    }
    try {
      WitQueryResult queryResult = client.queryRelationsByWiql(wiql, 0);
      WitRelationQueryHydrator.HydratedResult hydrated = WitRelationQueryHydrator.hydrate(client, queryResult);
      if (!hydrated.getMissingIds().isEmpty()) {
        throw new WitUnsupportedOperationException(
            "WIT relation query hydration is missing work item ids: " + hydrated.getMissingIds());
      }
      List<WorkItemRelationRow> rows = WitRelationUiMapper.toUiRows(queryResult);
      if (LOG.isDebugEnabled()) {
        LOG.debug("WIT REST queryWorkItemRelations: rows=" + rows.size()
            + " hydrated=" + hydrated.getWorkItems().size());
      }
      return WorkItemsQueryResult.withRelationRows(hydrated.getWorkItems(), rows);
    } catch (WitUnsupportedOperationException e) {
      throw e;
    } catch (WitHttpException e) {
      throw WitPluginExceptionMapper.toTfsException("query work item relations", e);
    } catch (Exception e) {
      throw WitPluginExceptionMapper.toTfsException("query work item relations", e);
    }
  }

  public WitSavedQuery getSavedQueryHierarchy(String projectName, Object projectOrComponent, String progressTitle)
      throws TfsException {
    WitClient client = witClientFactory.clientForProject(projectName);
    if (client == null) {
      throw new TfsException("WIT REST client is not available for saved queries.");
    }
    try {
      return client.getSavedQueryHierarchy(2);
    } catch (WitHttpException e) {
      throw WitPluginExceptionMapper.toTfsException("load saved WIT queries", e);
    } catch (Exception e) {
      throw WitPluginExceptionMapper.toTfsException("load saved WIT queries", e);
    }
  }

  public WitSavedQuery getSavedQuery(String projectName,
                                     String queryPathOrId,
                                     Object projectOrComponent,
                                     String progressTitle)
      throws TfsException {
    WitClient client = witClientFactory.clientForProject(projectName);
    if (client == null) {
      throw new TfsException("WIT REST client is not available for saved queries.");
    }
    try {
      return client.getSavedQuery(queryPathOrId, 2);
    } catch (WitHttpException e) {
      throw WitPluginExceptionMapper.toTfsException("load saved WIT query folder", e);
    } catch (Exception e) {
      throw WitPluginExceptionMapper.toTfsException("load saved WIT query folder", e);
    }
  }

  private WitClient witClient(Object projectOrComponent) {
    if (projectOrComponent instanceof String && hasText((String)projectOrComponent)) {
      return witClientFactory.clientForProject((String)projectOrComponent);
    }
    return witClientFactory.client();
  }

  private String witLegacyFallbackBlockedReason() {
    return witClientFactory.legacyFallbackBlockedReason();
  }

  private void guardTfvcLegacyFallback(String operation, String serverPath, String reason) throws TfsException {
    guardTfvcLegacyFallback(operation, serverPath, reason, null);
  }

  private void guardTfvcLegacyFallback(String operation,
                                       String serverPath,
                                       String reason,
                                       String legacyFallbackBlockedReason) throws TfsException {
    String blockedReason = legacyFallbackBlockedReason != null
        ? legacyFallbackBlockedReason
        : clientFactory.legacyFallbackBlockedReason(serverPath);
    if (blockedReason != null) {
      throw new TfsException("TFVC " + operation +
          " is not supported by Microsoft Entra REST-only authentication: " +
          safeReason(reason) + " " + blockedReason);
    }
  }

  private static String safeReason(String reason) {
    return reason == null || reason.trim().isEmpty() ? "Legacy fallback would be required." : reason.trim();
  }

  @Override
  public List queryHistory(WorkspaceInfo workspace,
                           String serverPath,
                           boolean recursive,
                           String user,
                           VersionSpec versionFrom,
                           VersionSpec versionTo,
                           Object projectOrComponent,
	                           String progressTitle,
	                           int maxCount) throws TfsException {
    String legacyFallbackBlockedReason = legacyFallbackBlockedReason(serverPath);
    if (!isRestHistoryVersion(versionFrom) || !isRestHistoryVersion(versionTo)) {
      guardTfvcLegacyFallback("query history", serverPath, "History version range is not supported by REST.",
          legacyFallbackBlockedReason);
      return super.queryHistory(workspace, serverPath, recursive, user, versionFrom, versionTo,
          projectOrComponent, progressTitle, maxCount);
    }
    VersionSpec itemVersion = versionTo instanceof ChangesetVersionSpec ? versionTo : LatestVersionSpec.INSTANCE;
    return queryHistory(workspace.getName(), workspace.getOwnerName(),
        createItemSpec(serverPath, recursive ? RecursionType.Full : null),
        user, itemVersion, versionFrom, versionTo, maxCount, projectOrComponent, progressTitle);
  }

  @Override
  public List queryHistory(String workspaceName,
                           String workspaceOwner,
                           ItemSpec itemSpec,
                           String user,
                           VersionSpec itemVersion,
                           VersionSpec versionFrom,
                           VersionSpec versionTo,
                           int maxCount,
                           Object projectOrComponent,
                           String progressTitle) throws TfsException {
    String path = itemSpec == null ? null : itemSpec.getItem();
    String legacyFallbackBlockedReason = legacyFallbackBlockedReason(path);
    long started = TfvcHistoryDiagnostics.start();
    if (path == null || !isServerPath(path) || itemSpec.getDid() != Integer.MIN_VALUE) {
      guardTfvcLegacyFallback("query history", path, "History item spec is not supported by REST.",
          legacyFallbackBlockedReason);
      List result = super.queryHistory(workspaceName, workspaceOwner, itemSpec, user, itemVersion, versionFrom, versionTo,
          maxCount, projectOrComponent, progressTitle);
      TfvcHistoryDiagnostics.info(LOG, "TFVC queryHistory legacy fallback: reason=unsupportedItemSpec changesets="
          + result.size()
          + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started)
          + " " + TfvcHistoryDiagnostics.pathMarker(path));
      return result;
    }
    TfvcClient client = clientFactory.clientForPath(path);
    if (client == null) {
      guardTfvcLegacyFallback("query history", path, "REST client is unavailable.", legacyFallbackBlockedReason);
      List result = super.queryHistory(workspaceName, workspaceOwner, itemSpec, user, itemVersion, versionFrom, versionTo,
          maxCount, projectOrComponent, progressTitle);
      TfvcHistoryDiagnostics.info(LOG, "TFVC queryHistory legacy fallback: reason=noRestClient changesets="
          + result.size()
          + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started)
          + " " + TfvcHistoryDiagnostics.pathMarker(path));
      return result;
    }
    try {
      List<Changeset> result = new ArrayList<Changeset>();
      int remaining = maxCount > 0 ? maxCount : Integer.MAX_VALUE;
      long anchorStarted = TfvcHistoryDiagnostics.start();
      TfvcItem historyItem = loadHistoryAnchorItem(client, path, itemVersion, versionTo);
      long anchorMs = TfvcHistoryDiagnostics.elapsedMillis(anchorStarted);
      Page<TfvcChangesetRef> page = client.listChangesets(historyQuery(path, user, versionFrom, versionTo),
          PageRequest.first(Math.min(CHANGESET_PAGE_SIZE, remaining)));
      int pages = 1;
      int detailLookups = 0;
      while (remaining > 0) {
        ProgressManager.checkCanceled();
        for (TfvcChangesetRef ref : page.getValues()) {
          ProgressManager.checkCanceled();
          TfvcChange matchingChange;
          if (historyItem == null) {
            detailLookups++;
            matchingChange = findMatchingChange(client, ref.getChangesetId(), path, itemSpec.getRecurse());
            registerRestChangeItemPaths(matchingChange == null
                ? Collections.<TfvcChange>emptyList()
                : Collections.singletonList(matchingChange));
          } else {
            matchingChange = shallowHistoryChange(historyItem, path, ref.getChangesetId(), itemSpec.getRecurse());
          }
          List<TfvcChange> changes = matchingChange == null
              ? Collections.<TfvcChange>emptyList()
              : Collections.singletonList(matchingChange);
          result.add(SoapTfvcMapper.toSoapChangeset(ref, changes, false));
          remaining--;
          if (remaining == 0) {
            break;
          }
        }
        if (remaining == 0 || !page.hasMore()) {
          break;
        }
        ProgressManager.checkCanceled();
        page = client.listChangesets(historyQuery(path, user, versionFrom, versionTo),
            new PageRequest(Math.min(CHANGESET_PAGE_SIZE, remaining), page.nextRequest().getSkip()));
        pages++;
      }
      TfvcHistoryDiagnostics.info(LOG, "TFVC REST queryHistory completed: changesets=" + result.size()
          + " pages=" + pages
          + " shallow=" + (historyItem != null)
          + " detailLookups=" + detailLookups
          + " maxCount=" + maxCount
          + " anchorMs=" + anchorMs
          + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started)
          + " " + TfvcHistoryDiagnostics.pathMarker(path));
      return result;
    } catch (Exception e) {
      TfvcHistoryDiagnostics.info(LOG, "TFVC REST queryHistory failed: error=" + e.getClass().getName()
          + " elapsedMs=" + TfvcHistoryDiagnostics.elapsedMillis(started)
          + " " + TfvcHistoryDiagnostics.pathMarker(path));
      throw TfvcPluginExceptionMapper.toTfsException("query history", e);
    }
  }

  @Override
  public void downloadItem(Project project, String downloadKey, OutputStream outputStream, String progressTitle)
      throws TfsException {
    if (!RestDownloadKey.isRestDownloadKey(downloadKey)) {
      guardTfvcLegacyFallback("download item", null, "Download key was not produced by the REST bridge.",
          legacyFallbackBlockedReason(null));
      super.downloadItem(project, downloadKey, outputStream, progressTitle);
      return;
    }
    RestDownloadKey key = RestDownloadKey.parse(downloadKey);
    if (!isServerPath(key.getPath())) {
      throw new TfsException("Modern TFVC REST download key does not contain a TFVC server path.");
    }
    TfvcClient client = clientFactory.clientForPath(key.getPath());
    if (client == null) {
      throw new TfsException("Modern TFVC REST download key cannot be handled because REST client is disabled.");
    }
    try {
      client.downloadItemContent(key.getPath(), TfvcVersionDescriptor.changeset(key.getChangeset()), outputStream);
      if (LOG.isDebugEnabled()) {
        LOG.debug("TFVC REST downloadItem streamed: changeset=" + key.getChangeset());
      }
    } catch (Exception e) {
      throw TfvcPluginExceptionMapper.toTfsException("download item content", e);
    }
  }

  private boolean canSafelyEnrichStatusItems(List itemSpecs, List extendedItems) {
    if (itemSpecs == null || itemSpecs.isEmpty() || extendedItems == null || extendedItems.isEmpty()) {
      return false;
    }
    if (extendedItems.size() > STATUS_EXTENDED_ENRICH_LIMIT) {
      return false;
    }
    for (Object itemSpecObject : itemSpecs) {
      ItemSpec itemSpec = (ItemSpec) itemSpecObject;
      if (itemSpec == null || itemSpec.getDid() != Integer.MIN_VALUE) {
        return false;
      }
      RecursionType recursion = itemSpec.getRecurse();
      if (recursion != null && recursion != RecursionType.None) {
        return false;
      }
    }
    return true;
  }

  private int enrichExtendedItemsFromRest(List extendedItems, int maxItems) throws Exception {
    if (extendedItems == null || extendedItems.isEmpty() || extendedItems.size() > maxItems) {
      return 0;
    }
    List<String> serverPaths = new ArrayList<String>();
    for (Object itemObject : extendedItems) {
      String serverPath = serverPath((ExtendedItem) itemObject);
      if (isServerPath(serverPath)) {
        serverPaths.add(serverPath);
      }
    }
    if (serverPaths.isEmpty() || !hasSingleTeamProject(serverPaths)) {
      return 0;
    }
    TfvcClient client = clientFactory.clientForPath(serverPaths.get(0));
    if (client == null) {
      return 0;
    }
    Map restItemsByPath = loadItemsBatch(client, serverPaths);
    int enriched = 0;
    for (Object itemObject : extendedItems) {
      ExtendedItem item = (ExtendedItem) itemObject;
      TfvcItem restItem = (TfvcItem) restItemsByPath.get(ExtendedItemMetadataMapper.key(serverPath(item)));
      if (restItem != null) {
        registerRestItemPath(restItem, serverPath(item));
        ExtendedItemMetadataMapper.mergeServerMetadata(item, restItem);
        enriched++;
      }
    }
    return enriched;
  }

  private Map loadItemsBatch(TfvcClient client, List<String> serverPaths) throws Exception {
    Map result = new LinkedHashMap();
    List<String> uniquePaths = new ArrayList<String>();
    for (String serverPath : serverPaths) {
      String key = ExtendedItemMetadataMapper.key(serverPath);
      if (key != null && !result.containsKey(key)) {
        result.put(key, null);
        uniquePaths.add(serverPath);
      }
    }
    for (int start = 0; start < uniquePaths.size(); start += EXTENDED_ITEM_BATCH_SIZE) {
      int end = Math.min(start + EXTENDED_ITEM_BATCH_SIZE, uniquePaths.size());
      List<TfvcItem> items = client.getItemsBatch(uniquePaths.subList(start, end), TfvcVersionDescriptor.latest());
      for (TfvcItem item : items) {
        if (item != null && item.getPath() != null) {
          result.put(ExtendedItemMetadataMapper.key(item.getPath()), item);
        }
      }
    }
    return result;
  }

  private Map resolveServerPathsByLocalPath(String workspaceName,
                                            String ownerName,
                                            List paths,
                                            Object projectOrComponent,
                                            boolean skipLegacyWorkspaceLookup)
      throws TfsException {
    Map result = new LinkedHashMap();
    for (Object pathObject : paths) {
      FilePath localPath = (FilePath) pathObject;
      WorkspaceInfo workspace = findWorkspace(workspaceName, ownerName, localPath, projectOrComponent,
          skipLegacyWorkspaceLookup);
      if (workspace == null) {
        continue;
      }
      Collection serverPaths = workspace.findServerPathsByLocalPathCached(localPath, false);
      String serverPath = firstValue(serverPaths);
      if (isServerPath(serverPath)) {
        result.put(localPath, serverPath);
      }
    }
    return result;
  }

  @Nullable
  private TfvcItem loadHistoryAnchorItem(TfvcClient client,
                                         String path,
                                         VersionSpec itemVersion,
                                         VersionSpec versionTo) throws Exception {
    TfvcVersionDescriptor version = versionDescriptor(itemVersion);
    if (version == null) {
      version = versionDescriptor(versionTo);
    }
    if (version == null) {
      return null;
    }
    try {
      TfvcItem item = client.getItem(path, version, false);
      registerRestItemPath(item, path);
      return item;
    } catch (TfvcUnsupportedOperationException e) {
      return null;
    } catch (TfvcHttpException e) {
      if (e.getStatusCode() == 404) {
        return null;
      }
      throw e;
    }
  }

  private TfvcChange shallowHistoryChange(TfvcItem anchorItem,
                                          String requestedPath,
                                          int changesetId,
                                          RecursionType recursionType) {
    String path = isServerPath(anchorItem.getPath()) ? anchorItem.getPath() : requestedPath;
    boolean folder = anchorItem.isFolder() || recursionType == RecursionType.Full;
    TfvcItem item = new TfvcItem(anchorItem.getItemId(), changesetId, path, folder, anchorItem.getSize(),
        anchorItem.getHashValue(), anchorItem.getEncoding(), null, anchorItem.getUrl());
    return new TfvcChange(item, "edit", null);
  }

  private void registerRestItemPath(TfvcItem item, String fallbackPath) {
    if (item == null || item.getItemId() == null) {
      return;
    }
    String path = isServerPath(item.getPath()) ? item.getPath() : fallbackPath;
    if (isServerPath(path)) {
      restItemPathsById.put(item.getItemId(), path);
    }
  }

  private void registerRestChangeItemPaths(List<TfvcChange> changes) {
    if (changes == null) {
      return;
    }
    for (TfvcChange change : changes) {
      if (change == null) {
        continue;
      }
      registerRestItemPath(change.getItem(), null);
      registerRestItemPath(change.getSourceServerItem(), null);
    }
  }

  private WorkspaceInfo findWorkspace(String workspaceName,
                                      String ownerName,
                                      FilePath localPath,
                                      Object projectOrComponent,
                                      boolean skipLegacyWorkspaceLookup)
      throws TfsException {
    WorkspaceInfo explicitWorkspace = explicitWorkspace(workspaceName, ownerName, localPath, projectOrComponent);
    if (explicitWorkspace != null || skipLegacyWorkspaceLookup) {
      return explicitWorkspace;
    }
    try {
      Collection workspaces = Workstation.getInstance().findWorkspaces(localPath, false, projectOrComponent);
      for (Object workspaceObject : workspaces) {
        WorkspaceInfo workspace = (WorkspaceInfo) workspaceObject;
        if (workspace == null || workspace.getServer() == null) {
          continue;
        }
        if (!serverUri.equals(workspace.getServer().getUri())) {
          continue;
        }
        if (!equalsIgnoreCase(workspaceName, workspace.getName())) {
          continue;
        }
        if (equalsIgnoreCase(ownerName, workspace.getOwnerName()) ||
            (ownerName != null && workspace.isWorkspaceOwner(ownerName))) {
          return workspace;
        }
      }
    } catch (ProcessCanceledException e) {
      throw e;
    } catch (TfsException e) {
      if (LOG.isDebugEnabled()) {
        LOG.debug("TFVC REST local-path workspace lookup failed with TFS error; trying explicit mappings: " + e.getClass().getName());
      }
    } catch (RuntimeException e) {
      if (LOG.isDebugEnabled()) {
        LOG.debug("TFVC REST local-path workspace lookup failed; trying explicit mappings: " + e.getClass().getName());
      }
    } catch (LinkageError e) {
      if (LOG.isDebugEnabled()) {
        LOG.debug("TFVC REST local-path workspace lookup unavailable; trying explicit mappings: " + e.getClass().getName());
      }
    }
    return explicitWorkspace(workspaceName, ownerName, localPath, projectOrComponent);
  }

  @Nullable
  private WorkspaceInfo explicitWorkspace(String workspaceName,
                                          String ownerName,
                                          FilePath localPath,
                                          Object projectOrComponent) {
    if (projectOrComponent instanceof Project) {
      RestTfvcExplicitWorkspaceMappingProvider.ExplicitMapping explicitMapping =
          RestTfvcExplicitWorkspaceMappingProvider.findMapping((Project) projectOrComponent, localPath, false);
      if (explicitMapping != null && isSameWorkspace(workspaceName, ownerName, explicitMapping.getWorkspace())) {
        return explicitMapping.getWorkspace();
      }
    }
    return null;
  }

  private Map legacyExtendedItemsOrEmpty(String workspaceName,
                                         String ownerName,
                                         List paths,
                                         DeletedState deletedState,
                                         Object projectOrComponent,
                                         String progressTitle,
                                         String legacyFallbackBlockedReason) throws TfsException {
    if (!canAttemptLegacyLocalStateMerge(workspaceName, ownerName, paths)) {
      if (LOG.isDebugEnabled()) {
        LOG.debug("TFVC REST getExtendedItems legacy local-state merge skipped; no matching no-prompt cached workspace.");
      }
      return Collections.emptyMap();
    }
    try {
      if (legacyFallbackBlockedReason != null || clientFactory.legacyFallbackBlockedReason(null) != null) {
        return Collections.emptyMap();
      }
      return super.getExtendedItems(workspaceName, ownerName, paths, deletedState, projectOrComponent, progressTitle);
    } catch (ProcessCanceledException e) {
      throw e;
    } catch (TfsException e) {
      if (LOG.isDebugEnabled()) {
        LOG.debug("TFVC REST getExtendedItems legacy local-state merge failed; continuing with REST metadata only: "
            + e.getClass().getName());
      }
      return Collections.emptyMap();
    }
  }

  private boolean canAttemptLegacyLocalStateMerge(String workspaceName, String ownerName, List paths) {
    if (paths == null || paths.isEmpty() || TfsRequestManager.shouldShowLoginDialog(serverUri)) {
      return false;
    }
    for (Object pathObject : paths) {
      if (!(pathObject instanceof FilePath)) {
        return false;
      }
      if (findCachedWorkspace(workspaceName, ownerName, (FilePath)pathObject) == null) {
        return false;
      }
    }
    return true;
  }

  private String legacyFallbackBlockedReason(String serverPath) {
    return clientFactory.legacyFallbackBlockedReason(serverPath);
  }

  private static String combineLegacyFallbackBlockedReasons(String first, String second) {
    return first != null ? first : second;
  }

  @Nullable
  private WorkspaceInfo findCachedWorkspace(String workspaceName, String ownerName, FilePath localPath) {
    try {
      Collection workspaces = Workstation.getInstance().findWorkspacesCached(localPath, false);
      for (Object workspaceObject : workspaces) {
        WorkspaceInfo workspace = (WorkspaceInfo)workspaceObject;
        if (isSameWorkspace(workspaceName, ownerName, workspace)) {
          return workspace;
        }
      }
    } catch (RuntimeException e) {
      return null;
    } catch (LinkageError e) {
      return null;
    }
    return null;
  }

  private boolean isSameWorkspace(String workspaceName, String ownerName, WorkspaceInfo workspace) {
    if (workspace == null || workspace.getServer() == null) {
      return false;
    }
    if (!serverUri.equals(workspace.getServer().getUri())) {
      return false;
    }
    if (!equalsIgnoreCase(workspaceName, workspace.getName())) {
      return false;
    }
    return equalsIgnoreCase(ownerName, workspace.getOwnerName()) ||
        (ownerName != null && workspace.isWorkspaceOwner(ownerName));
  }

  private static boolean hasSingleTeamProject(Collection serverPaths) {
    String teamProject = null;
    for (Object value : serverPaths) {
      String serverPath = (String) value;
      if (!isServerPath(serverPath)) {
        return false;
      }
      String current = VersionControlPath.getTeamProject(serverPath);
      if (teamProject == null) {
        teamProject = current;
      } else if (!equalsIgnoreCase(teamProject, current)) {
        return false;
      }
    }
    return true;
  }

  private static String serverPath(ExtendedItem item) {
    if (item == null) {
      return null;
    }
    if (isServerPath(item.getSitem())) {
      return item.getSitem();
    }
    return item.getTitem();
  }

  private static String firstItemSpecPath(List itemSpecs) {
    if (itemSpecs == null || itemSpecs.isEmpty()) {
      return null;
    }
    Object first = itemSpecs.get(0);
    if (!(first instanceof ItemSpec)) {
      return null;
    }
    return ((ItemSpec) first).getItem();
  }

  private static boolean isServerPath(String path) {
    return path != null && path.replace('\\', '/').startsWith("$/");
  }

  private static String firstValue(Collection values) {
    if (values == null || values.isEmpty()) {
      return null;
    }
    Object value = values.iterator().next();
    return value == null ? null : value.toString();
  }

  private static boolean equalsIgnoreCase(String left, String right) {
    if (left == null) {
      return right == null;
    }
    return right != null && left.equalsIgnoreCase(right);
  }

  private List<TfvcChange> loadAllChanges(TfvcClient client, int changesetId) throws Exception {
    List<TfvcChange> result = new ArrayList<TfvcChange>();
    Page<TfvcChange> page = client.getChangesetChanges(changesetId, PageRequest.first(CHANGE_PAGE_SIZE));
    while (true) {
      for (TfvcChange change : page.getValues()) {
        if (result.size() >= CHANGESET_CHANGE_LIMIT) {
          TfvcHistoryDiagnostics.info(LOG, "TFVC REST queryChangeset changes truncated: changeset="
              + changesetId + " loaded=" + result.size());
          return result;
        }
        result.add(change);
      }
      if (!page.hasMore()) {
        return result;
      }
      page = client.getChangesetChanges(changesetId, page.nextRequest());
    }
  }

  private List<TfvcChange> loadChangesetChangesWithEmbeddedFallback(TfvcClient client, int changesetId) throws Exception {
    try {
      return loadAllChanges(client, changesetId);
    } catch (TfvcUnsupportedOperationException e) {
      TfvcChangeset metadataWithEmbeddedChanges =
          client.getChangeset(changesetId, CHANGESET_EMBEDDED_CHANGE_LIMIT, false, true);
      List<TfvcChange> changes = metadataWithEmbeddedChanges.getChanges();
      if (metadataWithEmbeddedChanges.hasMoreChanges()) {
        TfvcHistoryDiagnostics.info(LOG, "TFVC REST queryChangeset embedded fallback truncated: changeset="
            + changesetId + " loaded=" + changes.size());
      }
      return changes;
    }
  }

  private List<TfvcLabel> loadAllLabels(TfvcClient client, String labelScope, String labelName, String owner)
      throws Exception {
    List<TfvcLabel> result = new ArrayList<TfvcLabel>();
    Page<TfvcLabel> page = client.listLabels(blankToNull(labelScope), blankToNull(labelName), blankToNull(owner),
        PageRequest.first(LABEL_PAGE_SIZE));
    while (true) {
      result.addAll(page.getValues());
      if (!page.hasMore()) {
        return result;
      }
      page = client.listLabels(blankToNull(labelScope), blankToNull(labelName), blankToNull(owner), page.nextRequest());
    }
  }

  private List<TfvcItem> loadAllLabelItems(TfvcClient client, String labelId) throws Exception {
    if (!hasText(labelId)) {
      throw new TfvcUnsupportedOperationException("TFVC label items require a REST label id.");
    }
    List<TfvcItem> result = new ArrayList<TfvcItem>();
    Page<TfvcItem> page = client.getLabelItems(labelId, PageRequest.first(LABEL_PAGE_SIZE));
    while (true) {
      result.addAll(page.getValues());
      if (!page.hasMore()) {
        return result;
      }
      page = client.getLabelItems(labelId, page.nextRequest());
    }
  }

  private List<WorkItem> hydrateWorkItems(WitClient client, List<Integer> ids) throws Exception {
    List<WorkItem> result = new ArrayList<WorkItem>();
    if (ids == null || ids.isEmpty()) {
      return result;
    }
    List<String> fields = workItemFields();
    for (int start = 0; start < ids.size(); start += WORK_ITEM_BATCH_SIZE) {
      int end = Math.min(start + WORK_ITEM_BATCH_SIZE, ids.size());
      List<WitWorkItem> items = client.getWorkItemsBatch(ids.subList(start, end), fields, "None", "Omit");
      for (WitWorkItem item : items) {
        result.add(WitWorkItemMapper.toLegacy(item));
      }
    }
    return result;
  }

  private static boolean isFlatWorkItemQuery(WitQueryResult queryResult) {
    if (queryResult == null) {
      return false;
    }
    String type = queryResult.getQueryType();
    return !hasText(type) || "flat".equalsIgnoreCase(type);
  }

  private static List<String> workItemFields() {
    List<String> result = new ArrayList<String>();
    result.add(WorkItemField.ID.getSerialized());
    result.add(WorkItemField.STATE.getSerialized());
    result.add(WorkItemField.TITLE.getSerialized());
    result.add(WorkItemField.REVISION.getSerialized());
    result.add(WorkItemField.TYPE.getSerialized());
    result.add(WorkItemField.REASON.getSerialized());
    result.add(WorkItemField.ASSIGNED_TO.getSerialized());
    return result;
  }

  private TfvcChange findMatchingChange(TfvcClient client, int changesetId, String path, RecursionType recursionType) throws Exception {
    TfvcChange first = null;
    Page<TfvcChange> page = client.getChangesetChanges(changesetId, PageRequest.first(CHANGE_PAGE_SIZE));
    while (true) {
      for (TfvcChange change : page.getValues()) {
        if (first == null) {
          first = change;
        }
        TfvcItem item = change.getItem();
        if (item != null && matches(path, item.getPath(), recursionType)) {
          return change;
        }
      }
      if (!page.hasMore()) {
        return first;
      }
      page = client.getChangesetChanges(changesetId, page.nextRequest());
    }
  }

  private static boolean matches(String requestedPath, String changedPath, RecursionType recursionType) {
    if (requestedPath == null || changedPath == null) {
      return false;
    }
    String requested = requestedPath.replace('\\', '/');
    String changed = changedPath.replace('\\', '/');
    if (requested.equalsIgnoreCase(changed)) {
      return true;
    }
    if (recursionType == RecursionType.Full) {
      String prefix = requested.endsWith("/") ? requested : requested + "/";
      return changed.regionMatches(true, 0, prefix, 0, prefix.length());
    }
    return false;
  }

  private static TfvcChangesetQuery historyQuery(String path, String user, VersionSpec versionFrom, VersionSpec versionTo) {
    TfvcChangesetQuery query = new TfvcChangesetQuery().itemPath(path).author(user);
    Integer fromId = changesetId(versionFrom);
    Integer toId = changesetId(versionTo);
    Instant fromDate = date(versionFrom);
    Instant toDate = date(versionTo);
    if (fromId != null) {
      query.fromId(fromId);
    }
    if (toId != null) {
      query.toId(toId);
    }
    if (fromDate != null) {
      query.fromDate(fromDate);
    }
    if (toDate != null) {
      query.toDate(toDate);
    }
    return query;
  }

  private static boolean isRestHistoryVersion(VersionSpec versionSpec) {
    return versionSpec == null
        || versionSpec instanceof LatestVersionSpec
        || versionSpec instanceof ChangesetVersionSpec
        || versionSpec instanceof DateVersionSpec;
  }

  private static TfvcVersionDescriptor versionDescriptor(VersionSpec versionSpec) {
    if (versionSpec == null || versionSpec instanceof LatestVersionSpec) {
      return TfvcVersionDescriptor.latest();
    }
    if (versionSpec instanceof ChangesetVersionSpec) {
      return TfvcVersionDescriptor.changeset(((ChangesetVersionSpec) versionSpec).getChangeSetId());
    }
    return null;
  }

  private static Integer changesetId(VersionSpec versionSpec) {
    if (versionSpec instanceof ChangesetVersionSpec) {
      return ((ChangesetVersionSpec) versionSpec).getChangeSetId();
    }
    return null;
  }

  private static Instant date(VersionSpec versionSpec) {
    if (versionSpec instanceof DateVersionSpec) {
      java.util.Date date = ((DateVersionSpec) versionSpec).getDate();
      return date == null ? null : date.toInstant();
    }
    return null;
  }

  private static String recursionName(RecursionType recursionType) {
    if (recursionType == RecursionType.Full) {
      return "Full";
    }
    if (recursionType == RecursionType.OneLevel) {
      return "OneLevel";
    }
    return "None";
  }

  private static int safeVersion(TfvcItem item) {
    return item == null ? Integer.MIN_VALUE : item.getVersion();
  }

  private static String itemPageFingerprint(List<TfvcItem> items) {
    if (items == null || items.isEmpty()) {
      return "empty";
    }
    TfvcItem first = items.get(0);
    TfvcItem last = items.get(items.size() - 1);
    return items.size() + ":"
        + itemFingerprint(first)
        + ":"
        + itemFingerprint(last);
  }

  private static String itemFingerprint(TfvcItem item) {
    if (item == null) {
      return "null";
    }
    return item.getItemId()
        + "|"
        + item.getVersion()
        + "|"
        + item.getPath()
        + "|"
        + item.isFolder();
  }

  private static boolean hasText(String value) {
    return value != null && !value.trim().isEmpty();
  }

  private static String blankToNull(String value) {
    return hasText(value) ? value.trim() : null;
  }
}
