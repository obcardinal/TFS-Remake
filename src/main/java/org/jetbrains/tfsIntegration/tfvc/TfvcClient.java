package org.jetbrains.tfsIntegration.tfvc;

import java.io.IOException;
import java.io.OutputStream;
import java.util.List;

public interface TfvcClient extends AutoCloseable {
  TfvcItem getItem(String path, TfvcVersionDescriptor version, boolean includeContent)
      throws IOException, InterruptedException, TfvcException;

  byte[] getItemContent(String path, TfvcVersionDescriptor version)
      throws IOException, InterruptedException, TfvcException;

  default void downloadItemContent(String path, TfvcVersionDescriptor version, OutputStream outputStream)
      throws IOException, InterruptedException, TfvcException {
    outputStream.write(getItemContent(path, version));
  }

  Page<TfvcItem> listItems(String scopePath, String recursionLevel, TfvcVersionDescriptor version, PageRequest page)
      throws IOException, InterruptedException, TfvcException;

  List<TfvcItem> getItemsBatch(List<String> paths, TfvcVersionDescriptor version)
      throws IOException, InterruptedException, TfvcException;

  Page<TfvcChangesetRef> listChangesets(TfvcChangesetQuery query, PageRequest page)
      throws IOException, InterruptedException, TfvcException;

  TfvcChangeset getChangeset(int changesetId, int maxChangeCount, boolean includeWorkItems, boolean includeSourceRename)
      throws IOException, InterruptedException, TfvcException;

  Page<TfvcChange> getChangesetChanges(int changesetId, PageRequest page)
      throws IOException, InterruptedException, TfvcException;

  TfvcChangeset createChangeset(TfvcChangesetCreateRequest request)
      throws IOException, InterruptedException, TfvcException;

  default TfvcChangeset updateChangesetComment(int changesetId, String comment)
      throws IOException, InterruptedException, TfvcException {
    throw new TfvcUnsupportedOperationException(
        "TFVC changeset comment update is not supported by this client.");
  }

  Page<TfvcShelveset> listShelvesets(String name, String owner, PageRequest page)
      throws IOException, InterruptedException, TfvcException;

  Page<TfvcLabel> listLabels(String labelScope, String name, String owner, PageRequest page)
      throws IOException, InterruptedException, TfvcException;

  Page<TfvcItem> getLabelItems(String labelId, PageRequest page)
      throws IOException, InterruptedException, TfvcException;

  List<TfvcBranch> getBranches(String scopePath, boolean includeDeleted)
      throws IOException, InterruptedException, TfvcException;

  TfvcShelveset getShelveset(String shelvesetId, boolean includeDetails, boolean includeWorkItems, int maxChangeCount)
      throws IOException, InterruptedException, TfvcException;

  Page<TfvcChange> getShelvesetChanges(String shelvesetId, PageRequest page)
      throws IOException, InterruptedException, TfvcException;

  List<TfvcWorkItem> getShelvesetWorkItems(String shelvesetId)
      throws IOException, InterruptedException, TfvcException;

  TfvcCapabilities getCapabilities() throws IOException, InterruptedException, TfvcException;

  @Override
  default void close() {
  }
}
