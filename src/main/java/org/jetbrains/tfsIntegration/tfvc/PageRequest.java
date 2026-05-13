package org.jetbrains.tfsIntegration.tfvc;

public final class PageRequest {
  private final int top;
  private final int skip;

  public PageRequest(int top, int skip) {
    if (top < 1) {
      throw new IllegalArgumentException("top must be >= 1");
    }
    if (skip < 0) {
      throw new IllegalArgumentException("skip must be >= 0");
    }
    this.top = top;
    this.skip = skip;
  }

  public static PageRequest first(int top) {
    return new PageRequest(top, 0);
  }

  public int getTop() {
    return top;
  }

  public int getSkip() {
    return skip;
  }

  public PageRequest next() {
    return new PageRequest(top, skip + top);
  }
}
