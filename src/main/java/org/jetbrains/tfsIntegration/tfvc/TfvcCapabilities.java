package org.jetbrains.tfsIntegration.tfvc;

public final class TfvcCapabilities {
  private final boolean restItems;
  private final boolean restChangesets;
  private final boolean restShelvesets;
  private final boolean restLabels;
  private final boolean restBranches;
  private final boolean restChangesetCreate;

  public TfvcCapabilities(boolean restItems, boolean restChangesets, boolean restShelvesets, boolean restLabels,
                          boolean restBranches, boolean restChangesetCreate) {
    this.restItems = restItems;
    this.restChangesets = restChangesets;
    this.restShelvesets = restShelvesets;
    this.restLabels = restLabels;
    this.restBranches = restBranches;
    this.restChangesetCreate = restChangesetCreate;
  }

  public static TfvcCapabilities restDefaults() {
    return new TfvcCapabilities(true, true, true, true, true, true);
  }

  public boolean hasRestItems() {
    return restItems;
  }

  public boolean hasRestChangesets() {
    return restChangesets;
  }

  public boolean hasRestShelvesets() {
    return restShelvesets;
  }

  public boolean hasRestLabels() {
    return restLabels;
  }

  public boolean hasRestBranches() {
    return restBranches;
  }

  public boolean hasRestChangesetCreate() {
    return restChangesetCreate;
  }
}
