package org.jetbrains.tfsIntegration.tfvc;

import java.io.IOException;
import java.io.OutputStream;
import java.util.List;
import java.util.Objects;

public final class CompositeTfvcClient implements TfvcClient {
  private final TfvcClient primary;
  private final LegacyTfvcFallbackAdapter fallback;

  public CompositeTfvcClient(TfvcClient primary, LegacyTfvcFallbackAdapter fallback) {
    this.primary = Objects.requireNonNull(primary, "primary");
    this.fallback = Objects.requireNonNull(fallback, "fallback");
  }

  @Override
  public TfvcItem getItem(String path, TfvcVersionDescriptor version, boolean includeContent)
      throws IOException, InterruptedException, TfvcException {
    try {
      return primary.getItem(path, version, includeContent);
    } catch (TfvcUnsupportedOperationException e) {
      return fallback.getItem(path, version, includeContent);
    }
  }

  @Override
  public byte[] getItemContent(String path, TfvcVersionDescriptor version)
      throws IOException, InterruptedException, TfvcException {
    try {
      return primary.getItemContent(path, version);
    } catch (TfvcUnsupportedOperationException e) {
      return fallback.getItemContent(path, version);
    }
  }

  @Override
  public void downloadItemContent(String path, TfvcVersionDescriptor version, OutputStream outputStream)
      throws IOException, InterruptedException, TfvcException {
    try {
      primary.downloadItemContent(path, version, outputStream);
    } catch (TfvcUnsupportedOperationException e) {
      fallback.downloadItemContent(path, version, outputStream);
    }
  }

  @Override
  public Page<TfvcItem> listItems(String scopePath, String recursionLevel, TfvcVersionDescriptor version, PageRequest page)
      throws IOException, InterruptedException, TfvcException {
    try {
      return primary.listItems(scopePath, recursionLevel, version, page);
    } catch (TfvcUnsupportedOperationException e) {
      return fallback.listItems(scopePath, recursionLevel, version, page);
    }
  }

  @Override
  public List<TfvcItem> getItemsBatch(List<String> paths, TfvcVersionDescriptor version)
      throws IOException, InterruptedException, TfvcException {
    try {
      return primary.getItemsBatch(paths, version);
    } catch (TfvcUnsupportedOperationException e) {
      return fallback.getItemsBatch(paths, version);
    }
  }

  @Override
  public Page<TfvcChangesetRef> listChangesets(TfvcChangesetQuery query, PageRequest page)
      throws IOException, InterruptedException, TfvcException {
    try {
      return primary.listChangesets(query, page);
    } catch (TfvcUnsupportedOperationException e) {
      return fallback.listChangesets(query, page);
    }
  }

  @Override
  public TfvcChangeset getChangeset(int changesetId, int maxChangeCount, boolean includeWorkItems, boolean includeSourceRename)
      throws IOException, InterruptedException, TfvcException {
    try {
      return primary.getChangeset(changesetId, maxChangeCount, includeWorkItems, includeSourceRename);
    } catch (TfvcUnsupportedOperationException e) {
      return fallback.getChangeset(changesetId, maxChangeCount, includeWorkItems, includeSourceRename);
    }
  }

  @Override
  public Page<TfvcChange> getChangesetChanges(int changesetId, PageRequest page)
      throws IOException, InterruptedException, TfvcException {
    try {
      return primary.getChangesetChanges(changesetId, page);
    } catch (TfvcUnsupportedOperationException e) {
      return fallback.getChangesetChanges(changesetId, page);
    }
  }

  @Override
  public TfvcChangeset createChangeset(TfvcChangesetCreateRequest request)
      throws IOException, InterruptedException, TfvcException {
    return primary.createChangeset(request);
  }

  @Override
  public TfvcChangeset updateChangesetComment(int changesetId, String comment)
      throws IOException, InterruptedException, TfvcException {
    return primary.updateChangesetComment(changesetId, comment);
  }

  @Override
  public Page<TfvcShelveset> listShelvesets(String name, String owner, PageRequest page)
      throws IOException, InterruptedException, TfvcException {
    try {
      return primary.listShelvesets(name, owner, page);
    } catch (TfvcUnsupportedOperationException e) {
      return fallback.listShelvesets(name, owner, page);
    }
  }

  @Override
  public Page<TfvcLabel> listLabels(String labelScope, String name, String owner, PageRequest page)
      throws IOException, InterruptedException, TfvcException {
    try {
      return primary.listLabels(labelScope, name, owner, page);
    } catch (TfvcUnsupportedOperationException e) {
      return fallback.listLabels(labelScope, name, owner, page);
    }
  }

  @Override
  public Page<TfvcItem> getLabelItems(String labelId, PageRequest page)
      throws IOException, InterruptedException, TfvcException {
    try {
      return primary.getLabelItems(labelId, page);
    } catch (TfvcUnsupportedOperationException e) {
      return fallback.getLabelItems(labelId, page);
    }
  }

  @Override
  public List<TfvcBranch> getBranches(String scopePath, boolean includeDeleted)
      throws IOException, InterruptedException, TfvcException {
    try {
      return primary.getBranches(scopePath, includeDeleted);
    } catch (TfvcUnsupportedOperationException e) {
      return fallback.getBranches(scopePath, includeDeleted);
    }
  }

  @Override
  public TfvcShelveset getShelveset(String shelvesetId, boolean includeDetails, boolean includeWorkItems, int maxChangeCount)
      throws IOException, InterruptedException, TfvcException {
    try {
      return primary.getShelveset(shelvesetId, includeDetails, includeWorkItems, maxChangeCount);
    } catch (TfvcUnsupportedOperationException e) {
      return fallback.getShelveset(shelvesetId, includeDetails, includeWorkItems, maxChangeCount);
    }
  }

  @Override
  public Page<TfvcChange> getShelvesetChanges(String shelvesetId, PageRequest page)
      throws IOException, InterruptedException, TfvcException {
    try {
      return primary.getShelvesetChanges(shelvesetId, page);
    } catch (TfvcUnsupportedOperationException e) {
      return fallback.getShelvesetChanges(shelvesetId, page);
    }
  }

  @Override
  public List<TfvcWorkItem> getShelvesetWorkItems(String shelvesetId)
      throws IOException, InterruptedException, TfvcException {
    try {
      return primary.getShelvesetWorkItems(shelvesetId);
    } catch (TfvcUnsupportedOperationException e) {
      return fallback.getShelvesetWorkItems(shelvesetId);
    }
  }

  @Override
  public TfvcCapabilities getCapabilities() throws IOException, InterruptedException, TfvcException {
    return primary.getCapabilities();
  }
}
