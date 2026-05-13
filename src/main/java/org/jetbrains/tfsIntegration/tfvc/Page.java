package org.jetbrains.tfsIntegration.tfvc;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

public final class Page<T> {
  private final List<T> values;
  private final PageRequest request;
  private final boolean hasMore;

  public Page(List<T> values, PageRequest request, boolean hasMore) {
    this.values = Collections.unmodifiableList(Objects.requireNonNull(values, "values"));
    this.request = Objects.requireNonNull(request, "request");
    this.hasMore = hasMore;
  }

  public List<T> getValues() {
    return values;
  }

  public PageRequest getRequest() {
    return request;
  }

  public boolean hasMore() {
    return hasMore;
  }

  public PageRequest nextRequest() {
    return request.next();
  }
}
