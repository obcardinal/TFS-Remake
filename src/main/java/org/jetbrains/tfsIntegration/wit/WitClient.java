package org.jetbrains.tfsIntegration.wit;

import java.io.Closeable;
import java.io.IOException;
import java.util.List;

public interface WitClient extends Closeable {
  WitQueryResult queryByWiql(String wiql, int top)
      throws IOException, InterruptedException, WitException;

  default WitQueryResult queryRelationsByWiql(String wiql, int top)
      throws IOException, InterruptedException, WitException {
    WitQueryResult result = queryByWiql(wiql, top);
    if (result == null || !result.isRelationQuery()) {
      throw new WitUnsupportedOperationException("Only WIT link query results are supported by this method.");
    }
    return result;
  }

  List<WitWorkItem> getWorkItemsBatch(List<Integer> ids,
                                      List<String> fields,
                                      String expand,
                                      String errorPolicy)
      throws IOException, InterruptedException, WitException;

  WitSavedQuery getSavedQueryHierarchy(int depth)
      throws IOException, InterruptedException, WitException;

  WitSavedQuery getSavedQuery(String queryPathOrId, int depth)
      throws IOException, InterruptedException, WitException;

  void linkChangeset(int workItemId, int changesetId)
      throws IOException, InterruptedException, WitException;

  @Override
  void close() throws IOException;
}
